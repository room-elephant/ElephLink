package com.roomelephant.elephlink.infra.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EnvironmentConfigurationTest {

  @Test
  void loadsCloudflare() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_CLOUDFLARE_EMAIL", "a@b.c",
        "ELEPHLINK_CLOUDFLARE_KEY", "key",
        "ELEPHLINK_CLOUDFLARE_ZONE_ID", "zone");

    assertEquals(new CloudflareConfig("a@b.c", "key", "zone"), configuration(env).cloudflare());
  }

  @Test
  void missingCloudflareSettingNamesTheVariable() {
    EnvironmentConfiguration configuration = configuration(Map.of(
        "ELEPHLINK_CLOUDFLARE_EMAIL", "a@b.c",
        "ELEPHLINK_CLOUDFLARE_KEY", "key"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, configuration::cloudflare);

    assertEquals("'ELEPHLINK_CLOUDFLARE_ZONE_ID' is required.", e.getMessage());
  }

  @Test
  void loadsDnsRecords() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_DNS_RECORDS", " a.example.com, b.example.com ,,",
        "ELEPHLINK_CRON_EXPRESSION", "0 * * * *",
        "ELEPHLINK_DNS_TIMEOUT_SECONDS", "3",
        "ELEPHLINK_REFRESH_INTERVAL_SECONDS", "600");

    assertEquals(new DnsRecordsConfig(List.of("a.example.com", "b.example.com"), "0 * * * *",
        Duration.ofSeconds(3), Duration.ofSeconds(600)), configuration(env).dnsRecords());
  }

  @Test
  void dnsRecordsDefaults() {
    DnsRecordsConfig config = configuration(Map.of("ELEPHLINK_DNS_RECORDS", "a.example.com")).dnsRecords();

    assertEquals("*/5 * * * *", config.cronExpression());
    assertEquals(Duration.ofSeconds(1), config.timeout());
    assertEquals(Duration.ofHours(1), config.refreshInterval());
  }

  @Test
  void recordsAreRequired() {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_CRON_EXPRESSION", "*/5 * * * *"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, configuration::dnsRecords);

    assertEquals("'ELEPHLINK_DNS_RECORDS' is required.", e.getMessage());
  }

  @Test
  void ipServicesDefaults() {
    assertEquals(new IpServiceConfig(EnvironmentConfiguration.DEFAULT_IP_SERVICES, Duration.ofSeconds(1)),
        configuration(Map.of()).ipServices());
  }

  @Test
  void loadsIpServices() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_IP_SERVICES", "https://ip1.test, https://ip2.test",
        "ELEPHLINK_IP_TIMEOUT_SECONDS", "7");

    assertEquals(new IpServiceConfig(List.of("https://ip1.test", "https://ip2.test"), Duration.ofSeconds(7)),
        configuration(env).ipServices());
  }

  private static EnvironmentConfiguration configuration(Map<String, String> env) {
    return new EnvironmentConfiguration(env::get);
  }
}
