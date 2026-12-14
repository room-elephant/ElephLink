package com.roomelephant.elephlink.adapters.ipservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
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
class IpServiceImplTest {
  @Mock
  private HttpClient httpClient;

  private IpServiceImpl ipService;

  @BeforeEach
  void setUp() {
    ipService = new IpServiceImpl(
        new IpServiceConfig(List.of("https://ip1.test", "https://ip2.test"), Duration.ofSeconds(2)), httpClient);
    assertTrue(ipService.init());
  }

  @Test
  void initBuildsRequestsWithTimeout() throws Exception {
    answer("ip1.test", "1.2.3.4");

    ipService.fetchCurrentIp();

    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(httpClient).send(captor.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    assertEquals("GET", captor.getValue().method());
    assertEquals(Optional.of(Duration.ofSeconds(2)), captor.getValue().timeout());
  }

  @Test
  void initRejectsInvalidUrl() {
    IpServiceImpl invalid = new IpServiceImpl(
        new IpServiceConfig(List.of("not a url with spaces"), Duration.ofSeconds(2)), httpClient);

    assertFalse(invalid.init());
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
  void interruptFallsThroughAndKeepsFlag() throws Exception {
    fail("ip1.test", new InterruptedException());
    answer("ip2.test", "5.6.7.8");

    assertEquals(Optional.of("5.6.7.8"), ipService.fetchCurrentIp());
    assertTrue(Thread.interrupted());
  }

  @Test
  void emptyWhenAllFail() throws Exception {
    fail("ip1.test", new IOException("down"));
    fail("ip2.test", new HttpTimeoutException("timed out"));

    assertEquals(Optional.empty(), ipService.fetchCurrentIp());
  }

  private void answer(String host, String body) throws Exception {
    @SuppressWarnings("unchecked")
    HttpResponse<String> response = mock(HttpResponse.class);
    when(response.body()).thenReturn(body);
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
