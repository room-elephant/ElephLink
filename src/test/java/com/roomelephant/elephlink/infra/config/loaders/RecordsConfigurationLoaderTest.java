package com.roomelephant.elephlink.infra.config.loaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class RecordsConfigurationLoaderTest {
  private static final String CRON = "cron-expression: \"*/5 * * * *\"\n";

  @TempDir
  Path dir;

  @Test
  void loadsAllSettings() throws IOException {
    DnsRecordsConfig config = load("records: [a.example.com]\n" + CRON
        + "timeout-in-seconds: 3\nrefresh-interval-in-seconds: 600\n");

    assertEquals(new DnsRecordsConfig(List.of("a.example.com"), "*/5 * * * *", Duration.ofSeconds(3),
        Duration.ofSeconds(600)), config);
  }

  @Test
  void defaultsWhenMissing() throws IOException {
    DnsRecordsConfig config = load("records: [a.example.com]\n" + CRON);

    assertEquals(Duration.ofSeconds(1), config.timeout());
    assertEquals(Duration.ofHours(1), config.refreshInterval());
  }

  @Test
  void singleRecordAsText() throws IOException {
    assertEquals(List.of("a.example.com"), load("records: a.example.com\n" + CRON).records());
  }

  @Test
  void longSecondsAccepted() throws IOException {
    DnsRecordsConfig config = load("records: [a.example.com]\n" + CRON + "refresh-interval-in-seconds: 3000000000\n");

    assertEquals(Duration.ofSeconds(3_000_000_000L), config.refreshInterval());
  }

  static Stream<Arguments> invalidSettings() {
    String records = "records: [a.example.com]\n";
    return Stream.of(
        Arguments.of("records: []\n" + CRON, "'records' must have at least one entry."),
        Arguments.of("records: [1]\n" + CRON, "'records' must only contain text values"),
        Arguments.of("records: ['  ']\n" + CRON, "'records' must only contain text values"),
        Arguments.of("records: {a: b}\n" + CRON, "'records' must be a text value or a list of them"),
        Arguments.of(CRON, "'records' is required."),
        Arguments.of(records, "'cron-expression' is required."),
        Arguments.of(records + "cron-expression: ' '\n", "'cron-expression' is required."),
        Arguments.of(records + "cron-expression: 5\n", "Put it in quotes."),
        Arguments.of(records + CRON + "timeout-in-seconds: 0\n", "must be a positive whole number of seconds"),
        Arguments.of(records + CRON + "timeout-in-seconds: -1\n", "must be a positive whole number of seconds"),
        Arguments.of(records + CRON + "timeout-in-seconds: 5s\n", "must be a positive whole number of seconds"),
        Arguments.of(records + CRON + "refresh-interval-in-seconds: 1.5\n", "must be a positive whole number"));
  }

  @ParameterizedTest
  @MethodSource("invalidSettings")
  void invalidSettingsNameTheFile(String content, String expected) throws IOException {
    Path file = write(content);

    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(Map.<String, String>of()::get);
    String path = file.toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains(file.toString()), e.getMessage());
    assertTrue(e.getMessage().contains(expected), e.getMessage());
  }

  @Test
  void missingCronNamesTheEnvVariable() throws IOException {
    Path file = write("records: [a.example.com]\n");

    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(Map.<String, String>of()::get);
    String path = file.toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("ELEPHLINK_CRON_EXPRESSION"), e.getMessage());
  }

  @Test
  void emptyFileWithoutEnv() throws IOException {
    Path file = write("");

    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(Map.<String, String>of()::get);
    String path = file.toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("No configurations found in file"), e.getMessage());
  }

  @Test
  void withoutPathUsesDefaultFileNextToTheJar() {
    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(Map.<String, String>of()::get);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(null));

    assertTrue(e.getMessage().contains("dns-records.yml' not found."), e.getMessage());
  }

  @Test
  void relativePathResolvedNextToTheJar() {
    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(Map.<String, String>of()::get);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load("conf/custom.yml"));

    assertTrue(e.getMessage().contains(Path.of("conf", "custom.yml").toString()), e.getMessage());
    assertTrue(e.getMessage().contains("not found."), e.getMessage());
  }

  @Test
  void zeroSecondsFromEnvIsRejectedNamingBothSources() throws IOException {
    Path file = write("records: [a.example.com]\n" + CRON);
    Map<String, String> env = Map.of("ELEPHLINK_DNS_TIMEOUT_SECONDS", "0");

    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(env::get);
    String path = file.toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().startsWith("In '" + file + "' and environment variables: "), e.getMessage());
    assertTrue(e.getMessage().contains("'timeout-in-seconds' must be a positive whole number of seconds, got: 0"),
        e.getMessage());
  }

  @Test
  void errorFromEnvAloneNamesEnvironmentVariables() {
    Map<String, String> env = Map.of("ELEPHLINK_DNS_RECORDS", "a.example.com");

    RecordsConfigurationLoader loader = new RecordsConfigurationLoader(env::get);
    String path = dir.resolve("absent.yml").toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().startsWith("In environment variables: 'cron-expression' is required."),
        e.getMessage());
  }

  @Test
  void envListSkipsEmptyEntries() {
    Map<String, String> env = Map.of("ELEPHLINK_DNS_RECORDS", "a.example.com,, b.example.com",
        "ELEPHLINK_CRON_EXPRESSION", "*/5 * * * *");

    DnsRecordsConfig config = new RecordsConfigurationLoader(env::get).load(dir.resolve("absent.yml").toString());

    assertEquals(List.of("a.example.com", "b.example.com"), config.records());
  }

  private DnsRecordsConfig load(String content) throws IOException {
    return new RecordsConfigurationLoader(Map.<String, String>of()::get).load(write(content).toString());
  }

  private Path write(String content) throws IOException {
    return Files.writeString(dir.resolve("dns-records.yml"), content);
  }
}
