package com.roomelephant.elephlink.infra.config.loaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IpServiceConfigurationLoaderTest {
  @TempDir
  Path dir;

  @Test
  void loadsServicesAndTimeout() throws IOException {
    Path file = write("services:\n  - https://ip1.test\n  - https://ip2.test\ntimeout-in-seconds: 4\n");

    IpServiceConfig config = new IpServiceConfigurationLoader(Map.<String, String>of()::get).load(file.toString());

    assertEquals(new IpServiceConfig(List.of("https://ip1.test", "https://ip2.test"), Duration.ofSeconds(4)), config);
  }

  @Test
  void defaultTimeoutOneSecond() throws IOException {
    Path file = write("services: [https://ip1.test]\n");

    IpServiceConfig config = new IpServiceConfigurationLoader(Map.<String, String>of()::get).load(file.toString());

    assertEquals(Duration.ofSeconds(1), config.timeout());
  }

  @Test
  void missingServicesNamesEnvVariable() throws IOException {
    Path file = write("timeout-in-seconds: 4\n");

    IpServiceConfigurationLoader loader = new IpServiceConfigurationLoader(Map.<String, String>of()::get);
    String path = file.toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(path));

    assertTrue(e.getMessage().contains("'services' is required."), e.getMessage());
    assertTrue(e.getMessage().contains("ELEPHLINK_IP_SERVICES"), e.getMessage());
  }

  @Test
  void envListOverridesFile() throws IOException {
    Path file = write("services: [https://file.test]\n");
    Map<String, String> env = Map.of("ELEPHLINK_IP_SERVICES", "https://env1.test, https://env2.test",
        "ELEPHLINK_IP_TIMEOUT_SECONDS", "7");

    IpServiceConfig config = new IpServiceConfigurationLoader(env::get).load(file.toString());

    assertEquals(new IpServiceConfig(List.of("https://env1.test", "https://env2.test"), Duration.ofSeconds(7)),
        config);
  }

  @Test
  void withoutPathUsesDefaultFileName() {
    IpServiceConfigurationLoader loader = new IpServiceConfigurationLoader(Map.<String, String>of()::get);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(null));

    assertTrue(e.getMessage().contains("ip-services.yml' not found."), e.getMessage());
  }

  private Path write(String content) throws IOException {
    return Files.writeString(dir.resolve("ip-services.yml"), content);
  }
}
