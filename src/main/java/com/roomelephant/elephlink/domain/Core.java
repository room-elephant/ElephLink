package com.roomelephant.elephlink.domain;

import com.roomelephant.elephlink.domain.model.DnsRecord;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.ErrorMessages;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Core {
  private final DnsRecordsConfig dnsRecordsConfig;
  private final DnsService dnsService;
  private final IpService ipService;
  private final TaskManager taskManager;
  private final Clock clock;

  // State of the last run in which every record was confirmed to match the external IP.
  private String lastSyncedIp;
  private Instant lastSyncedAt;

  public Core(DnsRecordsConfig dnsRecordsConfig, DnsService dnsService, IpService ipService,
              TaskManager taskManager) {
    this(dnsRecordsConfig, dnsService, ipService, taskManager, Clock.systemUTC());
  }

  Core(DnsRecordsConfig dnsRecordsConfig, DnsService dnsService, IpService ipService,
       TaskManager taskManager, Clock clock) {
    this.dnsRecordsConfig = dnsRecordsConfig;
    this.dnsService = dnsService;
    this.ipService = ipService;
    this.taskManager = taskManager;
    this.clock = clock;
  }

  /**
   * Validates the configuration. Offline checks run first, so a bad cron expression or IP service URL is
   * reported even when the network is down.
   *
   * @throws IllegalArgumentException if the configuration is invalid.
   * @throws com.roomelephant.elephlink.domain.model.RequestFailedException if Cloudflare could not be reached.
   */
  public void validateConfigurations() {
    initializeTaskManager();
    initializeIpServices();
    initializeDnsService();
  }

  public void start() {
    log.debug("Configure job schedule.");
    taskManager.execute(this::task, 0);
    Runtime.getRuntime().addShutdownHook(new Thread(taskManager::shutdown));
  }

  private void initializeDnsService() {
    boolean hasInitiated = dnsService.init();
    if (!hasInitiated) {
      throw new IllegalArgumentException("DNS service token is not valid.");
    }

    for (String dnsRecord : dnsRecordsConfig.records()) {
      Optional<DnsRecord> cfDnsRecord = dnsService.getDnsRecord(dnsRecord);
      if (cfDnsRecord.isEmpty()) {
        throw new IllegalArgumentException("Record '" + dnsRecord + "' does not exist. Please create one first.");
      }
    }
  }

  private void initializeTaskManager() {
    boolean hasValidExpression = taskManager.validateCronExpression();
    if (!hasValidExpression) {
      throw new IllegalArgumentException("Cron expression is not valid. Please insert a UNIX cron expression.");
    }
  }

  private void initializeIpServices() {
    boolean hasInitialized = ipService.init();
    if (!hasInitialized) {
      throw new IllegalArgumentException("Invalid ip service configuration. Add only valid url.");
    }
  }


  private void task() {
    Optional<String> curr = ipService.fetchCurrentIp();
    if (curr.isEmpty()) {
      log.warn("Unable to fetch external IP.");
      return;
    }
    String currentIp = curr.get();
    log.info("Current external IP address is {}.", currentIp);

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
    String previousIp = dnsRecord.getContent();
    if (currentIp.equals(previousIp)) {
      log.debug("Cloudflare record '{}' already uses ip {}.", recordName, currentIp);
      return true;
    }

    dnsRecord.setContent(currentIp);
    if (dnsService.updateRecord(dnsRecord)) {
      log.info("Successfully updated cloudflare record '{}' to use ip {} instead of {}.", recordName, currentIp,
          previousIp);
      return true;
    }
    log.warn("Failed to update cloudflare record '{}' to use ip {}.", recordName, currentIp);
    return false;
  }
}
