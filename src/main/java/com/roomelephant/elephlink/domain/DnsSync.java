package com.roomelephant.elephlink.domain;

import com.roomelephant.elephlink.common.ErrorMessages;
import com.roomelephant.elephlink.domain.model.DnsRecord;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the configured DNS records pointing at the external IP address.
 *
 * <p>It remembers the IP and time of the last run in which every record was confirmed to use the external IP, so
 * later runs skip the DNS service until the IP changes or the refresh interval passes. Not thread-safe: runs must not
 * overlap.</p>
 */
public class DnsSync {
  private static final Logger log = LoggerFactory.getLogger(DnsSync.class);

  private final DnsRecordsConfig dnsRecordsConfig;
  private final DnsService dnsService;
  private final IpService ipService;
  private final Clock clock;

  private String lastSyncedIp;
  private Instant lastSyncedAt;

  public DnsSync(DnsRecordsConfig dnsRecordsConfig, DnsService dnsService, IpService ipService, Clock clock) {
    this.dnsRecordsConfig = dnsRecordsConfig;
    this.dnsService = dnsService;
    this.ipService = ipService;
    this.clock = clock;
  }

  /**
   * Checks that every configured record exists.
   *
   * @throws IllegalArgumentException if a record is missing or the DNS service refused the request.
   * @throws com.roomelephant.elephlink.domain.model.RequestFailedException if the request failed in a way that may
   *         pass on a later attempt.
   */
  public void verifyRecords() {
    for (String dnsRecord : dnsRecordsConfig.records()) {
      Optional<DnsRecord> cfDnsRecord = dnsService.getDnsRecord(dnsRecord);
      if (cfDnsRecord.isEmpty()) {
        throw new IllegalArgumentException("Record '" + dnsRecord + "' does not exist. Please create one first.");
      }
    }
  }

  /**
   * Makes every record point to the current external IP. The DNS service is only asked when the IP changed since
   * the last successful run, or when the refresh interval has passed. Failures are logged, never thrown.
   */
  public void sync() {
    Optional<String> curr = ipService.fetchCurrentIp();
    if (curr.isEmpty()) {
      log.warn("Unable to fetch external IP.");
      return;
    }
    String currentIp = curr.get();
    if (currentIp.equals(lastSyncedIp)) {
      log.debug("External IP address is still {}.", currentIp);
    } else {
      log.info("Current external IP address is {}.", currentIp);
    }

    Instant now = clock.instant();
    if (!isSyncNeeded(currentIp, now)) {
      log.debug("No IP change detected and refresh not due. Skipping cloudflare check.");
      return;
    }

    boolean allSynced = true;
    for (String recordName : dnsRecordsConfig.records()) {
      try {
        allSynced &= syncRecord(recordName, currentIp);
      } catch (Exception e) {
        allSynced = false;
        log.warn("Could not update cloudflare record '{}' to use ip {}: {}", recordName, currentIp,
            ErrorMessages.describe(e));
        log.debug("Failed to update cloudflare record '{}'.", recordName, e);
      }
    }

    if (allSynced) {
      lastSyncedIp = currentIp;
      lastSyncedAt = now;
    } else {
      lastSyncedIp = null;
      lastSyncedAt = null;
      log.warn("Not all records are using ip {}. Retrying on next execution.", currentIp);
    }
  }

  private boolean isSyncNeeded(String currentIp, Instant now) {
    if (lastSyncedIp == null || !lastSyncedIp.equals(currentIp)) {
      return true;
    }
    return !now.isBefore(lastSyncedAt.plus(dnsRecordsConfig.refreshInterval()));
  }

  /**
   * Makes the record point to the given IP.
   *
   * @return {@code true} if the record uses the IP afterwards.
   */
  private boolean syncRecord(String recordName, String currentIp) {
    Optional<DnsRecord> cfDnsRecord = dnsService.getDnsRecord(recordName);
    if (cfDnsRecord.isEmpty()) {
      log.error("Cloudflare record '{}' no longer exists. Please create it again.", recordName);
      return false;
    }

    DnsRecord dnsRecord = cfDnsRecord.get();
    String previousIp = dnsRecord.content();
    if (currentIp.equals(previousIp)) {
      log.debug("Cloudflare record '{}' already uses ip {}.", recordName, currentIp);
      return true;
    }

    if (dnsService.updateRecord(dnsRecord.withContent(currentIp))) {
      log.info("Successfully updated cloudflare record '{}' to use ip {} instead of {}.", recordName, currentIp,
          previousIp);
      return true;
    }
    log.warn("Failed to update cloudflare record '{}' to use ip {}.", recordName, currentIp);
    return false;
  }
}
