package com.roomelephant.elephlink.infra.config.loaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnvConfigurationTest {

  @TempDir
  Path dir;

  @Test
  void fileOnlyKeepsWorking() throws IOException {
    Path file = write("cloudflare.yml", "email: a@b.c\nkey: file-key\nzoneIdentifier: file-zone\n");

    CloudflareConfig config = new CloudflareConfigurationLoader(Map.<String, String>of()::get).load(file.toString());

    assertEquals(new CloudflareConfig("a@b.c", "file-key", "file-zone"), config);
  }

  @Test
  void envOverridesFileSettings() throws IOException {
    Path file = write("cloudflare.yml", "email: a@b.c\nkey: file-key\nzoneIdentifier: file-zone\n");
    Map<String, String> env = Map.of("ELEPHLINK_CLOUDFLARE_KEY", "env-key");

    CloudflareConfig config = new CloudflareConfigurationLoader(env::get).load(file.toString());

    assertEquals(new CloudflareConfig("a@b.c", "env-key", "file-zone"), config);
  }

  @Test
  void envAloneWorksWithoutTheFile() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_DNS_RECORDS", " a.example.com, b.example.com ,,",
        "ELEPHLINK_CRON_EXPRESSION", "*/5 * * * *",
        "ELEPHLINK_DNS_TIMEOUT_SECONDS", "3",
        "ELEPHLINK_REFRESH_INTERVAL_SECONDS", "600");

    DnsRecordsConfig config = new RecordsConfigurationLoader(env::get).load(missing("dns-records.yml"));

    assertEquals(List.of("a.example.com", "b.example.com"), config.records());
    assertEquals("*/5 * * * *", config.cronExpression());
    assertEquals(Duration.ofSeconds(3), config.timeout());
    assertEquals(Duration.ofSeconds(600), config.refreshInterval());
  }

  @Test
  void envFillsAnEmptyFile() throws IOException {
    Path file = write("ip-services.yml", "");
    Map<String, String> env = Map.of("ELEPHLINK_IP_SERVICES", "https://api.ipify.org");

    IpServiceConfig config = new IpServiceConfigurationLoader(env::get).load(file.toString());

    assertEquals(List.of("https://api.ipify.org"), config.services());
    assertEquals(Duration.ofSeconds(1), config.timeout());
  }

  @Test
  void missingFileWithoutEnvIsAnError() {
    IpServiceConfigurationLoader loader = new IpServiceConfigurationLoader(Map.<String, String>of()::get);
    String path = missing("ip-services.yml");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("not found"), e.getMessage());
  }

  @Test
  void missingRequiredSettingNamesTheEnvVariable() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_CLOUDFLARE_EMAIL", "a@b.c",
        "ELEPHLINK_CLOUDFLARE_KEY", "env-key");
    CloudflareConfigurationLoader loader = new CloudflareConfigurationLoader(env::get);
    String path = missing("cloudflare.yml");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().startsWith("In environment variables: 'zoneIdentifier' is required."), e.getMessage());
    assertTrue(e.getMessage().contains("ELEPHLINK_CLOUDFLARE_ZONE_ID"), e.getMessage());
  }

  @Test
  void invalidSecondsNamesTheEnvVariable() {
    Map<String, String> env = Map.of(
        "ELEPHLINK_IP_SERVICES", "https://api.ipify.org",
        "ELEPHLINK_IP_TIMEOUT_SECONDS", "1s");
    IpServiceConfigurationLoader loader = new IpServiceConfigurationLoader(env::get);
    String path = missing("ip-services.yml");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("'ELEPHLINK_IP_TIMEOUT_SECONDS'"), e.getMessage());
  }

  @Test
  void valueCanBeReadFromASecretFile() throws IOException {
    Path secret = write("cf_key", "secret-key\n");
    Map<String, String> env = Map.of(
        "ELEPHLINK_CLOUDFLARE_EMAIL", "a@b.c",
        "ELEPHLINK_CLOUDFLARE_KEY_FILE", secret.toString(),
        "ELEPHLINK_CLOUDFLARE_ZONE_ID", "zone");

    CloudflareConfig config = new CloudflareConfigurationLoader(env::get).load(missing("cloudflare.yml"));

    assertEquals("secret-key", config.key());
  }

  @Test
  void valueAndSecretFileTogetherIsAnError() throws IOException {
    Path secret = write("cf_key", "secret-key");
    Map<String, String> env = Map.of(
        "ELEPHLINK_CLOUDFLARE_KEY", "env-key",
        "ELEPHLINK_CLOUDFLARE_KEY_FILE", secret.toString());
    CloudflareConfigurationLoader loader = new CloudflareConfigurationLoader(env::get);
    String path = missing("cloudflare.yml");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("not both"), e.getMessage());
  }

  @Test
  void unreadableSecretFileIsAnError() {
    Map<String, String> env = Map.of("ELEPHLINK_CLOUDFLARE_KEY_FILE", missing("cf_key"));
    CloudflareConfigurationLoader loader = new CloudflareConfigurationLoader(env::get);
    String path = missing("cloudflare.yml");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("ELEPHLINK_CLOUDFLARE_KEY_FILE"), e.getMessage());
  }

  private Path write(String name, String content) throws IOException {
    return Files.writeString(dir.resolve(name), content);
  }

  private String missing(String name) {
    return dir.resolve(name).toString();
  }
}
