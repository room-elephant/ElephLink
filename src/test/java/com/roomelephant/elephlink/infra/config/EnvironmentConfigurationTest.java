package com.roomelephant.elephlink.infra.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EnvironmentConfigurationTest {
  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T12:00:00Z"), ZoneOffset.UTC);

  @Test
  void loadsCloudflare() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_CLOUDFLARE_KEY", "key",
        "ELEPHLINK_CLOUDFLARE_ZONE_ID", "zone",
        "ELEPHLINK_DNS_TIMEOUT_SECONDS", "3");

    assertEquals(new CloudflareConfig("key", "zone", Duration.ofSeconds(3)), configuration(env).cloudflare());
  }

  @Test
  void cloudflareTimeoutDefaultsToOneSecond() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_CLOUDFLARE_KEY", "key",
        "ELEPHLINK_CLOUDFLARE_ZONE_ID", "zone");

    assertEquals(Duration.ofSeconds(5), configuration(env).cloudflare().timeout());
  }

  @Test
  void missingCloudflareSettingNamesTheVariable() {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_CLOUDFLARE_KEY", "key"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, configuration::cloudflare);

    assertEquals("'ELEPHLINK_CLOUDFLARE_ZONE_ID' is required.", e.getMessage());
  }

  @Test
  void loadsDnsRecords() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_DNS_RECORDS", " a.example.com, b.example.com ,,",
        "ELEPHLINK_REFRESH_INTERVAL_SECONDS", "600");

    assertEquals(new DnsRecordsConfig(List.of("a.example.com", "b.example.com"), Duration.ofSeconds(600)),
        configuration(env).dnsRecords());
  }

  @Test
  void dnsRecordsDefaults() {
    DnsRecordsConfig config = configuration(Map.of("ELEPHLINK_DNS_RECORDS", "a.example.com")).dnsRecords();

    assertEquals(Duration.ofHours(1), config.refreshInterval());
  }

  @Test
  void recordsAreRequired() {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_REFRESH_INTERVAL_SECONDS", "3"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, configuration::dnsRecords);

    assertEquals("'ELEPHLINK_DNS_RECORDS' is required.", e.getMessage());
  }

  @Test
  void scheduleDefaultsToEveryFiveMinutes() {
    assertEquals("*/5 * * * *", configuration(Map.of()).schedule(CLOCK).asString());
  }

  @Test
  void loadsSchedule() {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_CRON_EXPRESSION", "0 * * * *"));

    assertEquals("0 * * * *", configuration.schedule(CLOCK).asString());
  }

  @Test
  void rejectsUnparsableSchedule() {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_CRON_EXPRESSION", "not a cron"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> configuration.schedule(CLOCK));

    assertTrue(e.getMessage().startsWith(
        "'ELEPHLINK_CRON_EXPRESSION' is not a valid UNIX cron expression, got 'not a cron': "), e.getMessage());
  }

  @Test
  void rejectsScheduleThatNeverRuns() {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_CRON_EXPRESSION", "0 0 30 2 *"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> configuration.schedule(CLOCK));

    assertTrue(e.getMessage().contains("never matches a date"), e.getMessage());
  }

  @Test
  void ipServicesDefaults() {
    IpServiceConfig config = configuration(Map.of()).ipServices();

    assertEquals(EnvironmentConfiguration.DEFAULT_IP_SERVICES.stream().map(URI::create).toList(), config.services());
    assertEquals(Duration.ofSeconds(5), config.timeout());
  }

  @Test
  void loadsIpServices() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_IP_SERVICES", "https://ip1.test, http://ip2.test/ip",
        "ELEPHLINK_IP_TIMEOUT_SECONDS", "7");

    assertEquals(new IpServiceConfig(List.of(URI.create("https://ip1.test"), URI.create("http://ip2.test/ip")),
        Duration.ofSeconds(7)), configuration(env).ipServices());
  }

  @ParameterizedTest
  @ValueSource(strings = {"not a url with spaces", "ftp://ip.test", "ip.test", "https:///ip"})
  void rejectsInvalidIpService(String service) {
    EnvironmentConfiguration configuration = configuration(Map.of("ELEPHLINK_IP_SERVICES", service));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, configuration::ipServices);

    assertTrue(e.getMessage().startsWith("'ELEPHLINK_IP_SERVICES' has an invalid URL '" + service + "': "),
        e.getMessage());
  }

  private static EnvironmentConfiguration configuration(Map<String, String> env) {
    return new EnvironmentConfiguration(env::get);
  }
}
