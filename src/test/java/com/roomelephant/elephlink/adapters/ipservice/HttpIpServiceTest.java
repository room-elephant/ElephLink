package com.roomelephant.elephlink.adapters.ipservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatcher;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HttpIpServiceTest {
  @Mock
  private HttpClient httpClient;

  private HttpIpService ipService;
  private final Logger logger = Logger.getLogger(HttpIpService.class.getName());
  private final List<LogRecord> logs = new CopyOnWriteArrayList<>();
  private final Handler capture = new Handler() {
    @Override
    public void publish(LogRecord logRecord) {
      logs.add(logRecord);
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
  };

  @BeforeEach
  void setUp() {
    ipService = new HttpIpService(new IpServiceConfig(
        List.of(URI.create("https://ip1.test"), URI.create("https://ip2.test")), Duration.ofSeconds(2)), httpClient);
    logger.addHandler(capture);
  }

  @AfterEach
  void tearDown() {
    logger.removeHandler(capture);
  }

  @Test
  void sendsGetWithTimeout() throws Exception {
    answer("ip1.test", "1.2.3.4");

    ipService.fetchCurrentIp();

    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(httpClient).send(captor.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    assertEquals("GET", captor.getValue().method());
    assertEquals(Optional.of(Duration.ofSeconds(2)), captor.getValue().timeout());
  }

  @Test
  void returnsFirstValidIp() throws Exception {
    answer("ip1.test", "1.2.3.4\n");

    assertEquals(Optional.of("1.2.3.4"), ipService.fetchCurrentIp());

    verify(httpClient, never()).send(argThat(host("ip2.test")),
        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"256.1.1.1", "::1", "<html>error</html>", "1.2.3", ""})
  void skipsInvalidBodies(String body) throws Exception {
    answer("ip1.test", body);
    answer("ip2.test", "5.6.7.8");

    assertEquals(Optional.of("5.6.7.8"), ipService.fetchCurrentIp());
  }

  @Test
  void warnsWhenBodyIsNotAnIpv4Address() throws Exception {
    answer("ip1.test", "2001:db8::1");
    answer("ip2.test", "5.6.7.8");

    ipService.fetchCurrentIp();

    assertEquals(List.of("https://ip1.test did not answer with an IPv4 address."), warnings());
  }

  @Test
  void skipsAndWarnsOnErrorStatus() throws Exception {
    answer("ip1.test", 500, "1.2.3.4");
    answer("ip2.test", "5.6.7.8");

    assertEquals(Optional.of("5.6.7.8"), ipService.fetchCurrentIp());
    assertEquals(List.of("https://ip1.test answered with HTTP status 500."), warnings());
  }

  @Test
  void warnsOnTimeout() throws Exception {
    fail("ip1.test", new HttpTimeoutException("timed out"));
    answer("ip2.test", "5.6.7.8");

    ipService.fetchCurrentIp();

    assertEquals(List.of("https://ip1.test did not answer within 2 seconds."), warnings());
  }

  @Test
  void noWarningWhenFirstServiceAnswers() throws Exception {
    answer("ip1.test", "1.2.3.4");

    ipService.fetchCurrentIp();

    assertEquals(List.of(), warnings());
  }

  @Test
  void fallsThroughOnTimeout() throws Exception {
    fail("ip1.test", new HttpTimeoutException("timed out"));
    answer("ip2.test", "5.6.7.8");

    assertEquals(Optional.of("5.6.7.8"), ipService.fetchCurrentIp());
  }

  @Test
  void fallsThroughOnIoError() throws Exception {
    fail("ip1.test", new IOException("no route to host"));
    answer("ip2.test", "5.6.7.8");

    assertEquals(Optional.of("5.6.7.8"), ipService.fetchCurrentIp());
  }

  @Test
  void interruptStopsAndKeepsFlag() throws Exception {
    fail("ip1.test", new InterruptedException());

    assertEquals(Optional.empty(), ipService.fetchCurrentIp());
    assertTrue(Thread.interrupted());
    verify(httpClient, never()).send(argThat(host("ip2.test")),
        ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
  }

  @Test
  void emptyWhenAllFail() throws Exception {
    fail("ip1.test", new IOException("down"));
    fail("ip2.test", new HttpTimeoutException("timed out"));

    assertEquals(Optional.empty(), ipService.fetchCurrentIp());
  }

  private List<String> warnings() {
    return logs.stream()
        .filter(logRecord -> logRecord.getLevel() == Level.WARNING)
        .map(LogRecord::getMessage)
        .toList();
  }

  private void answer(String host, String body) throws Exception {
    answer(host, 200, body);
  }

  private void answer(String host, int status, String body) throws Exception {
    @SuppressWarnings("unchecked")
    HttpResponse<String> response = mock(HttpResponse.class);
    when(response.statusCode()).thenReturn(status);
    lenient().when(response.body()).thenReturn(body);
    when(httpClient.send(argThat(host(host)), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
        .thenReturn(response);
  }

  private void fail(String host, Exception exception) throws Exception {
    when(httpClient.send(argThat(host(host)), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
        .thenThrow(exception);
  }

  private static ArgumentMatcher<HttpRequest> host(String host) {
    return request -> request != null && host.equals(request.uri().getHost());
  }
}
