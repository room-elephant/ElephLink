package com.roomelephant.elephlink.component;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.moreThanOrExactly;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.roomelephant.elephlink.component.ComponentEnvironment.HOME;
import static com.roomelephant.elephlink.component.ComponentEnvironment.NAS;
import static com.roomelephant.elephlink.component.ComponentEnvironment.awaitLog;
import static com.roomelephant.elephlink.component.ComponentEnvironment.wireMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.matching.UrlPathPattern;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.testcontainers.containers.GenericContainer;

/**
 * Follows one ElephLink container from startup to shutdown. Each step relies on the ones before it.
 *
 * <p>When the {@code elephlink.metadata.dir} system property names a directory, the container runs with GraalVM's
 * tracing agent and the native-image metadata it records is written there, unless a step failed.</p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SyncStoryIT {
  private static final String TIME_ZONE = "Pacific/Kiritimati";
  private static final String FIRST_IP = "203.0.113.10";
  private static final String SECOND_IP = "203.0.113.20";
  private static final String HOME_ID = "rec-home";
  private static final String NAS_ID = "rec-nas";
  private static final Duration SOON = Duration.ofSeconds(30);
  private static final Duration NEXT_SCHEDULED_RUN = Duration.ofSeconds(90);
  private static final DateTimeFormatter LOG_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
      .withZone(ZoneId.of(TIME_ZONE));

  private static final String METADATA_DIRECTORY = System.getProperty("elephlink.metadata.dir");
  private static final String METADATA_FILE = "reachability-metadata.json";
  private static final String TRACE_DIRECTORY = "/tmp/metadata";

  private static GenericContainer<?> elephlink;
  private static boolean failed;

  @RegisterExtension
  static final TestExecutionExceptionHandler FAILURE_RECORDER = (context, exception) -> {
    failed = true;
    throw exception;
  };

  @BeforeAll
  static void createContainer() {
    ComponentEnvironment.reset();
    Map<String, String> env = ComponentEnvironment.validEnv();
    env.put("TZ", TIME_ZONE);
    String[] tracing = METADATA_DIRECTORY == null ? new String[0]
        : new String[] {"-agentlib:native-image-agent=config-output-dir=" + TRACE_DIRECTORY};
    elephlink = ComponentEnvironment.elephlink(env, tracing);
  }

  @AfterAll
  static void removeContainer() throws IOException {
    try {
      if (METADATA_DIRECTORY != null && !failed) {
        Path directory = Files.createDirectories(Path.of(METADATA_DIRECTORY));
        elephlink.copyFileFromContainer(TRACE_DIRECTORY + "/" + METADATA_FILE,
            directory.resolve(METADATA_FILE).toString());
      }
    } finally {
      elephlink.stop();
    }
  }

  @Test
  @Order(1)
  void retriesUntilCloudflareAnswers() {
    ComponentEnvironment.stubList(503, "");
    elephlink.start();
    awaitLog(elephlink, "Retrying the configuration check", SOON);

    ComponentEnvironment.stubIp(FIRST_IP);
    ComponentEnvironment.stubUpdates();
    ComponentEnvironment.stubRecord(HOME, HOME_ID, "1.1.1.1");
    ComponentEnvironment.stubRecord(NAS, NAS_ID, FIRST_IP);

    awaitLog(elephlink, "Running now", SOON);
    wireMock().verifyThat(moreThanOrExactly(2), getRequestedFor(urlPathEqualTo(ComponentEnvironment.RECORDS_PATH))
        .withQueryParam("name", equalTo(HOME)));
  }

  @Test
  @Order(2)
  void fallsBackToTheNextIpService() {
    awaitLog(elephlink, "Current external IP address is " + FIRST_IP, SOON);

    wireMock().verifyThat(moreThanOrExactly(1),
        getRequestedFor(urlPathEqualTo(ComponentEnvironment.DOWN_IP_SERVICE_PATH)));
    wireMock().verifyThat(moreThanOrExactly(1),
        getRequestedFor(urlPathEqualTo(ComponentEnvironment.UP_IP_SERVICE_PATH)));
  }

  @Test
  @Order(3)
  void updatesOnlyTheWrongRecord() {
    awaitLog(elephlink, "Successfully updated cloudflare record '" + HOME + "' to use ip " + FIRST_IP, SOON);

    wireMock().verifyThat(1, updateOf(HOME_ID, FIRST_IP)
        .withHeader("Authorization", equalTo("Bearer " + ComponentEnvironment.TOKEN)));
    wireMock().verifyThat(0, patchRequestedFor(recordPath(NAS_ID)));
    assertEquals("HTTP/2.0", wireMock().find(updateOf(HOME_ID, FIRST_IP)).getFirst().getProtocol());
  }

  @Test
  @Order(4)
  void followsAnIpChange() {
    ComponentEnvironment.stubRecord(HOME, HOME_ID, FIRST_IP);
    ComponentEnvironment.stubRecord(NAS, NAS_ID, FIRST_IP);
    ComponentEnvironment.stubIp(SECOND_IP);

    awaitLog(elephlink, "Successfully updated cloudflare record '" + NAS + "' to use ip " + SECOND_IP,
        NEXT_SCHEDULED_RUN);

    wireMock().verifyThat(1, updateOf(HOME_ID, SECOND_IP));
    wireMock().verifyThat(1, updateOf(NAS_ID, SECOND_IP));
  }

  @Test
  @Order(5)
  void usesTheConfiguredTimeZone() {
    String firstLine = elephlink.getLogs().lines()
        .filter(line -> line.contains("Starting Elephlink"))
        .findFirst()
        .orElseThrow();

    ZonedDateTime logged = ZonedDateTime.parse(firstLine.substring(0, 19), LOG_TIME);
    Duration age = Duration.between(logged, ZonedDateTime.now()).abs();
    assertTrue(age.compareTo(Duration.ofMinutes(5)) < 0, firstLine);
  }

  @Test
  @Order(6)
  void stopsOnRequest() {
    elephlink.getDockerClient().stopContainerCmd(elephlink.getContainerId()).withTimeout(10).exec();

    assertEquals(143, ComponentEnvironment.exitCode(elephlink));
  }

  private static RequestPatternBuilder updateOf(String recordId, String ip) {
    return patchRequestedFor(recordPath(recordId)).withRequestBody(equalToJson("{\"content\": \"" + ip + "\"}"));
  }

  private static UrlPathPattern recordPath(String recordId) {
    return urlPathEqualTo(ComponentEnvironment.RECORDS_PATH + "/" + recordId);
  }
}
