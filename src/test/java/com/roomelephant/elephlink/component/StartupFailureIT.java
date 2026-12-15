package com.roomelephant.elephlink.component;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.roomelephant.elephlink.component.ComponentEnvironment.HOME;
import static com.roomelephant.elephlink.component.ComponentEnvironment.NAS;
import static com.roomelephant.elephlink.component.ComponentEnvironment.TOKEN;
import static com.roomelephant.elephlink.component.ComponentEnvironment.validEnv;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.component.ComponentEnvironment.RunResult;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

class StartupFailureIT {
  @BeforeEach
  void reset() {
    ComponentEnvironment.reset();
  }

  @Test
  void noConfigurationExits() {
    RunResult result = ComponentEnvironment.runToExit(Map.of());

    assertEquals(1, result.exitCode(), result.logs());
    assertLogged(result.logs(), "Invalid configuration");
    assertLogged(result.logs(), "ELEPHLINK_DNS_RECORDS");
  }

  @Test
  void rejectedTokenExits() {
    ComponentEnvironment.stubList(401, """
        {"success": false, "errors": [{"code": 10000, "message": "Authentication error"}]}
        """);

    RunResult result = ComponentEnvironment.runToExit(validEnv(), "-Dlog.level=DEBUG");

    assertEquals(1, result.exitCode(), result.logs());
    assertLogged(result.logs(), "Authentication error");
    assertLogged(result.logs(), "Check the API token and the zone identifier");
    assertLogged(result.logs(), "DEBUG");
    assertFalse(result.logs().contains(TOKEN), result.logs());
  }

  @Test
  void missingRecordExits() {
    ComponentEnvironment.stubRecord(HOME, "rec-home", "203.0.113.10");
    ComponentEnvironment.stubMissingRecord(NAS);

    RunResult result = ComponentEnvironment.runToExit(validEnv());

    assertEquals(1, result.exitCode(), result.logs());
    assertLogged(result.logs(), "Record 'nas.example.com' does not exist");
  }

  @Test
  void untrustedCertificateIsRefused() throws InterruptedException {
    ComponentEnvironment.stubRecord(HOME, "rec-home", "203.0.113.10");
    ComponentEnvironment.stubRecord(NAS, "rec-nas", "203.0.113.10");

    try (GenericContainer<?> container = ComponentEnvironment.untrusting(validEnv())) {
      container.start();
      ComponentEnvironment.awaitLog(container, "Could not reach Cloudflare", Duration.ofSeconds(30));
    }

    ComponentEnvironment.wireMock().verifyThat(0, anyRequestedFor(anyUrl()));
  }

  private static void assertLogged(String logs, String text) {
    assertTrue(logs.contains(text), () -> "'" + text + "' was not logged. Logs:\n" + logs);
  }
}
