package com.roomelephant.elephlink.adapters.cloudflare;

import static com.roomelephant.elephlink.adapters.cloudflare.DnsRecordsResponse.DnsRecordType.A;
import static com.roomelephant.elephlink.adapters.cloudflare.TokenVerifyResponse.Status.ACTIVE;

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

  private static final String TOKEN_VALIDATION_URL = "/user/tokens/verify";
  private static final String LIST_RECORDS = "/zones/%s/dns_records?type=%s&name=%s";
  private static final String UPDATE_RECORDS = "/zones/%s/dns_records/%s";
  private static final String BEARER = "Bearer ";
  private static final String AUTHORIZATION = "Authorization";
  private static final String X_AUTH_EMAIL = "X-Auth-Email";

  private final CloudflareConfig cloudflareConfig;
  private final CfRequest client;

  public CloudFlareService(CloudflareConfig cloudflareConfig, Duration timeout, HttpClient httpClient,
                           String baseUrl) {
    this.cloudflareConfig = cloudflareConfig;
    this.client = new CfRequest(httpClient, baseUrl, timeout);
  }

  @Override
  public boolean init() {
    Map<String, String> headers = Map.of(AUTHORIZATION, BEARER + cloudflareConfig.key());
    TokenVerifyResponse response = client.get(TOKEN_VALIDATION_URL, headers, TokenVerifyResponse.class);

    return response.success() && response.result() != null && ACTIVE.equals(response.result().status());
  }

  @Override
  public Optional<DnsRecord> getDnsRecord(String recordName) {
    Map<String, String> headers = getAuthHeaders();
    String requestUrl = LIST_RECORDS.formatted(cloudflareConfig.zoneIdentifier(), A,
        URLEncoder.encode(recordName, StandardCharsets.UTF_8));
    DnsRecordsResponse response = client.get(requestUrl, headers, DnsRecordsResponse.class);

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
    Map<String, String> headers = getAuthHeaders();
    String requestUrl = UPDATE_RECORDS.formatted(cloudflareConfig.zoneIdentifier(), dnsRecord.id());

    UpdateRecordResponse response = client.patch(requestUrl, headers, dnsRecord, UpdateRecordResponse.class);

    if (!response.success()) {
      log.warn("Cloudflare refused to update record '{}': {}.", dnsRecord.name(), response.describeErrors());
      return false;
    }
    return true;
  }

  private Map<String, String> getAuthHeaders() {
    return Map.of(AUTHORIZATION, BEARER + cloudflareConfig.key(),
        X_AUTH_EMAIL, cloudflareConfig.email());
  }
}
