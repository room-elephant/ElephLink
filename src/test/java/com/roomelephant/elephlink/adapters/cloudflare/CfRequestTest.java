package com.roomelephant.elephlink.adapters.cloudflare;

import static com.roomelephant.elephlink.adapters.RequestBodies.bodyOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CfRequestTest {
  private static final String AUTH_ERROR =
      "{\"success\":false,\"errors\":[{\"code\":10000,\"message\":\"Authentication error\"}]}";

  @Mock
  private HttpClient httpClient;
  @Mock
  private HttpResponse<String> response;

  private CfRequest cfRequest;

  @BeforeEach
  void setUp() {
    cfRequest = new CfRequest(httpClient, "https://cf.test/v4", Duration.ofSeconds(3));
  }

  @Test
  void getSendsHeadersToBaseUrl() throws Exception {
    answer(200, "{\"success\":true}");

    cfRequest.get("/path", Map.of("Authorization", "Bearer k"), UpdateRecordResponse.class);

    HttpRequest request = sentRequest();
    assertEquals(URI.create("https://cf.test/v4/path"), request.uri());
    assertEquals("GET", request.method());
    assertEquals(List.of("application/json"), request.headers().allValues("Accept"));
    assertEquals(List.of("Bearer k"), request.headers().allValues("Authorization"));
    assertEquals(Optional.of(Duration.ofSeconds(3)), request.timeout());
  }

  @Test
  void patchSendsJsonBody() throws Exception {
    answer(200, "{\"success\":true}");

    cfRequest.patch("/p", Map.of(), Map.of("content", "1.2.3.4"), UpdateRecordResponse.class);

    HttpRequest request = sentRequest();
    assertEquals("PATCH", request.method());
    assertEquals("{\"content\":\"1.2.3.4\"}", bodyOf(request));
  }

  @Test
  void parsesSuccessfulResponse() throws Exception {
    answer(200, "{\"success\":true}");

    assertTrue(cfRequest.get("/p", Map.of(), UpdateRecordResponse.class).success());
  }

  @ParameterizedTest
  @ValueSource(ints = {429, 500, 503})
  void rateLimitAndServerErrorsAreRetryable(int status) throws Exception {
    answer(status, "<html>busy</html>");

    RequestFailedException e = assertThrows(RequestFailedException.class,
        () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(e.getMessage().contains("HTTP status " + status), e.getMessage());
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403})
  void rejectedCredentialsAreConfigurationErrors(int status) throws Exception {
    answer(status, AUTH_ERROR);

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(e.getMessage().contains("Authentication error (code 10000)"), e.getMessage());
    assertTrue(e.getMessage().contains("Check the API token and the zone identifier"), e.getMessage());
  }

  @Test
  void unauthorizedWithHtmlBody() throws Exception {
    answer(401, "<html>denied</html>");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(e.getMessage().contains("response was not JSON"), e.getMessage());
  }

  @Test
  void timeoutIsRetryable() throws Exception {
    sendThrows(new HttpTimeoutException("timed out"));

    RequestFailedException e = assertThrows(RequestFailedException.class,
        () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(e.getMessage().contains("within 3 seconds"), e.getMessage());
  }

  @Test
  void ioErrorIsRetryable() throws Exception {
    sendThrows(new IOException("connection reset"));

    RequestFailedException e = assertThrows(RequestFailedException.class,
        () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(e.getMessage().contains("Could not reach Cloudflare"), e.getMessage());
    assertTrue(e.getMessage().contains("connection reset"), e.getMessage());
  }

  @Test
  void interruptKeepsFlag() throws Exception {
    sendThrows(new InterruptedException());

    assertThrows(RequestFailedException.class, () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(Thread.interrupted());
  }

  @Test
  void unreadableJsonIsRetryable() throws Exception {
    answer(200, "not json");

    RequestFailedException e = assertThrows(RequestFailedException.class,
        () -> cfRequest.get("/p", Map.of(), UpdateRecordResponse.class));

    assertTrue(e.getMessage().contains("Could not read Cloudflare's answer"), e.getMessage());
  }

  private void answer(int status, String body) throws Exception {
    when(httpClient.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
        .thenReturn(response);
    when(response.statusCode()).thenReturn(status);
    lenient().when(response.body()).thenReturn(body);
  }

  private void sendThrows(Exception exception) throws Exception {
    when(httpClient.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
        .thenThrow(exception);
  }

  private HttpRequest sentRequest() throws Exception {
    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(httpClient).send(captor.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    return captor.getValue();
  }
}
