package com.roomelephant.elephlink.adapters.cloudflare;

import static com.roomelephant.elephlink.adapters.cloudflare.DnsRecordsResponse.DnsRecordType.A;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.domain.DnsService;
import com.roomelephant.elephlink.domain.model.DnsRecord;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CloudFlareService implements DnsService {
  private static final Logger log = LoggerFactory.getLogger(CloudFlareService.class);

  private static final String LIST_RECORDS = "/zones/%s/dns_records?type=%s&name=%s";
  private static final String UPDATE_RECORDS = "/zones/%s/dns_records/%s";

  private final CloudflareConfig cloudflareConfig;
  private final CfRequest client;
  private final Map<String, String> authHeaders;

  public CloudFlareService(CloudflareConfig cloudflareConfig, Duration timeout, HttpClient httpClient,
                           String baseUrl) {
    this.cloudflareConfig = cloudflareConfig;
    this.client = new CfRequest(httpClient, baseUrl, timeout);
    this.authHeaders = Map.of("Authorization", "Bearer " + cloudflareConfig.key());
  }

  @Override
  public Optional<DnsRecord> getDnsRecord(String recordName) {
    String requestUrl = LIST_RECORDS.formatted(cloudflareConfig.zoneIdentifier(), A,
        URLEncoder.encode(recordName, StandardCharsets.UTF_8));
    DnsRecordsResponse response = client.get(requestUrl, authHeaders, DnsRecordsResponse.class);

    if (!response.success()) {
      throw new IllegalArgumentException(
          "Cloudflare refused to list record '" + recordName + "': " + response.describeErrors() + ".");
    }
    List<DnsRecordsResponse.RecordResponse> records = response.result();
    if (records == null || records.isEmpty()) {
      return Optional.empty();
    }
    if (records.size() > 1) {
      throw new IllegalArgumentException("'" + recordName + "' has " + records.size()
          + " A records; ElephLink can only manage a name with exactly one.");
    }

    DnsRecordsResponse.RecordResponse rawDnsRecord = records.getFirst();
    return Optional.of(new DnsRecord(
        rawDnsRecord.id(),
        DnsRecord.Type.valueOf(rawDnsRecord.type().name()),
        rawDnsRecord.name(),
        rawDnsRecord.content(),
        rawDnsRecord.ttl()
    ));
  }

  @Override
  public boolean updateRecord(DnsRecord dnsRecord) {
    String requestUrl = UPDATE_RECORDS.formatted(cloudflareConfig.zoneIdentifier(), dnsRecord.id());

    UpdateRecordResponse response = client.patch(requestUrl, authHeaders, dnsRecord, UpdateRecordResponse.class);

    if (!response.success()) {
      log.warn("Cloudflare refused to update record '{}': {}.", dnsRecord.name(), response.describeErrors());
      return false;
    }
    return true;
  }
}
