package com.roomelephant.elephlink.component;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.tomakehurst.wiremock.client.WireMock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.output.WaitingConsumer;
import org.testcontainers.containers.startupcheck.StartupCheckStrategy;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

/**
 * Runs the ElephLink image under test next to a WireMock server that answers as Cloudflare and as the IP services.
 *
 * <p>The image is named by the {@code elephlink.image} system property.</p>
 */
final class ComponentEnvironment {
  static final String TOKEN = "component-token";
  static final String ZONE = "zone123";
  static final String HOME = "home.example.com";
  static final String NAS = "nas.example.com";
  static final String RECORDS_PATH = "/client/v4/zones/" + ZONE + "/dns_records";
  static final String DOWN_IP_SERVICE_PATH = "/down";
  static final String UP_IP_SERVICE_PATH = "/up";

  private static final String IMAGE = System.getProperty("elephlink.image", "elephlink:jvm");
  private static final String STORE_PASSWORD = "changeit";
  private static final String KEYSTORE = "/certs/server.p12";
  private static final String TRUSTSTORE = "/certs/truststore.p12";
  private static final int READABLE = 0644;
  private static final int ADMIN_PORT = 8080;

  private static final Network NETWORK = Network.newNetwork();
  private static final Path CERTIFICATES = createCertificates();
  private static final WireMock WIRE_MOCK = startWireMock();

  private ComponentEnvironment() {
  }

  static WireMock wireMock() {
    return WIRE_MOCK;
  }

  static void reset() {
    WIRE_MOCK.removeMappings();
    WIRE_MOCK.resetRequests();
  }

  static void stubRecord(String name, String id, String content) {
    stubRecordList(name, """
        [{"id": "%s", "name": "%s", "type": "A", "content": "%s", "proxied": true, "ttl": 1}]
        """.formatted(id, name, content));
  }

  static void stubMissingRecord(String name) {
    stubRecordList(name, "[]");
  }

  static void stubList(int status, String body) {
    WIRE_MOCK.register(get(urlPathEqualTo(RECORDS_PATH)).willReturn(aResponse().withStatus(status).withBody(body)));
  }

  static void stubUpdates() {
    WIRE_MOCK.register(patch(urlPathMatching(RECORDS_PATH + "/.+")).willReturn(okJson("""
        {"success": true, "errors": [], "messages": [], "result": {}}
        """)));
  }

  static void stubIp(String ip) {
    WIRE_MOCK.register(any(urlPathEqualTo(DOWN_IP_SERVICE_PATH)).willReturn(aResponse().withStatus(503)));
    WIRE_MOCK.register(get(urlPathEqualTo(UP_IP_SERVICE_PATH)).willReturn(aResponse().withBody(ip)));
  }

  static Map<String, String> validEnv() {
    Map<String, String> env = new HashMap<>();
    env.put("ELEPHLINK_CLOUDFLARE_KEY", TOKEN);
    env.put("ELEPHLINK_CLOUDFLARE_ZONE_ID", ZONE);
    env.put("ELEPHLINK_DNS_RECORDS", HOME + "," + NAS);
    env.put("ELEPHLINK_IP_SERVICES",
        "https://ip.mock" + DOWN_IP_SERVICE_PATH + ",https://ip.mock" + UP_IP_SERVICE_PATH);
    env.put("ELEPHLINK_CRON_EXPRESSION", "* * * * *");
    return env;
  }

  static GenericContainer<?> elephlink(Map<String, String> env, String... javaOpts) {
    List<String> options = new ArrayList<>(List.of(
        "-Djavax.net.ssl.trustStore=" + TRUSTSTORE,
        "-Djavax.net.ssl.trustStorePassword=" + STORE_PASSWORD,
        "-Djavax.net.ssl.trustStoreType=PKCS12"));
    options.addAll(List.of(javaOpts));
    return untrusting(env)
        .withEnv("JAVA_OPTS", String.join(" ", options))
        .withCopyFileToContainer(certificate("truststore.p12"), TRUSTSTORE);
  }

  static GenericContainer<?> untrusting(Map<String, String> env) {
    return new GenericContainer<>(IMAGE).withNetwork(NETWORK).withEnv(env);
  }

  static RunResult runToExit(Map<String, String> env, String... javaOpts) {
    try (GenericContainer<?> container = elephlink(env, javaOpts)
        .withStartupCheckStrategy(new ExitedCheck().withTimeout(Duration.ofSeconds(30)))) {
      container.start();
      return new RunResult(exitCode(container), container.getLogs());
    }
  }

  static long exitCode(GenericContainer<?> container) {
    return container.getCurrentContainerInfo().getState().getExitCodeLong();
  }

  /**
   * Waits until the container has logged the text.
   */
  static void awaitLog(GenericContainer<?> container, String text, Duration timeout) {
    WaitingConsumer output = new WaitingConsumer();
    container.followOutput(output);
    try {
      output.waitUntil(frame -> frame.getUtf8String().contains(text), Math.toIntExact(timeout.toSeconds()),
          TimeUnit.SECONDS);
    } catch (TimeoutException e) {
      throw new AssertionError("'" + text + "' was not logged within " + timeout + ". Logs:\n"
          + container.getLogs(), e);
    }
  }

  private static void stubRecordList(String name, String records) {
    WIRE_MOCK.register(get(urlPathEqualTo(RECORDS_PATH)).withQueryParam("name", equalTo(name)).willReturn(okJson("""
        {"success": true, "errors": [], "messages": [], "result": %s}
        """.formatted(records))));
  }

  private static WireMock startWireMock() {
    GenericContainer<?> server = new GenericContainer<>("wiremock/wiremock:3.13.2")
        .withNetwork(NETWORK)
        .withNetworkAliases("api.cloudflare.com", "ip.mock")
        .withExposedPorts(ADMIN_PORT)
        .withCopyFileToContainer(certificate("server.p12"), KEYSTORE)
        .withCommand("--port", String.valueOf(ADMIN_PORT), "--https-port", "443", "--https-keystore", KEYSTORE,
            "--keystore-type", "PKCS12", "--keystore-password", STORE_PASSWORD,
            "--key-manager-password", STORE_PASSWORD)
        .waitingFor(Wait.forHttp("/__admin/mappings").forPort(ADMIN_PORT));
    server.start();
    return new WireMock(server.getHost(), server.getMappedPort(ADMIN_PORT));
  }

  private static MountableFile certificate(String file) {
    return MountableFile.forHostPath(CERTIFICATES.resolve(file), READABLE);
  }

  private static Path createCertificates() {
    try {
      Path directory = Files.createTempDirectory("elephlink-certificates");
      keytool(directory, "-genkeypair", "-alias", "mock", "-keyalg", "RSA", "-keysize", "2048",
          "-sigalg", "SHA256withRSA", "-dname", "CN=api.cloudflare.com",
          "-ext", "san=dns:api.cloudflare.com,dns:ip.mock", "-validity", "2", "-keystore", "server.p12");
      keytool(directory, "-exportcert", "-alias", "mock", "-file", "server.crt", "-keystore", "server.p12");
      keytool(directory, "-importcert", "-noprompt", "-alias", "mock", "-file", "server.crt",
          "-keystore", "truststore.p12");
      return directory;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while creating the certificates.", e);
    }
  }

  private static void keytool(Path directory, String... arguments) throws IOException, InterruptedException {
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
    command.addAll(List.of(arguments));
    command.addAll(List.of("-storetype", "PKCS12", "-storepass", STORE_PASSWORD));
    Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes());
    if (process.waitFor() != 0) {
      throw new IllegalStateException("keytool failed: " + output);
    }
  }

  record RunResult(long exitCode, String logs) {
  }

  private static final class ExitedCheck extends StartupCheckStrategy {
    @Override
    public StartupStatus checkStartupState(DockerClient dockerClient, String containerId) {
      InspectContainerResponse.ContainerState state = getCurrentState(dockerClient, containerId);
      return "exited".equals(state.getStatus()) ? StartupStatus.SUCCESSFUL : StartupStatus.NOT_YET_KNOWN;
    }
  }
}
