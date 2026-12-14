package com.roomelephant.elephlink.adapters.cloudflare;

import static com.roomelephant.elephlink.adapters.RequestBodies.bodyOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.domain.model.DnsRecord;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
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
class CloudFlareServiceTest {
  private static final String RECORD = """
      {"id":"rec-1","zone_id":"zone-1","zone_name":"example.com","name":"home.example.com","type":"A",
       "content":"1.1.1.1","proxiable":true,"proxied":false,"ttl":1,"settings":{},"meta":{},"comment":null,
       "tags":[],"created_on":"2025-01-01T00:00:00.000000Z","modified_on":"2025-01-01T00:00:00.000000Z"}""";

  @Mock
  private HttpClient httpClient;
  @Mock
  private HttpResponse<String> response;

  private CloudFlareService service;

  @BeforeEach
  void setUp() {
    service = new CloudFlareService(new CloudflareConfig("me@example.com", "secret-key", "zone-1"),
        Duration.ofSeconds(3), httpClient, "https://cf.test/v4");
  }

  @Test
  void initSendsBearerToken() throws Exception {
    answer("{\"success\":true,\"errors\":[],\"result\":{\"id\":\"t\",\"status\":\"active\"}}");

    assertTrue(service.init());

    HttpRequest request = sentRequest();
    assertEquals(URI.create("https://cf.test/v4/user/tokens/verify"), request.uri());
    assertEquals(List.of("Bearer secret-key"), request.headers().allValues("Authorization"));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{\"success\":true,\"errors\":[],\"result\":{\"status\":\"disabled\"}}",
      "{\"success\":true,\"errors\":[],\"result\":{\"status\":\"expired\"}}",
      "{\"success\":false,\"errors\":[],\"result\":{\"status\":\"active\"}}",
      "{\"success\":true,\"errors\":[],\"result\":null}"
  })
  void initFalseForUnusableToken(String body) throws Exception {
    answer(body);

    assertFalse(service.init());
  }

  @Test
  void getDnsRecordEncodesNameAndSendsEmail() throws Exception {
    answer(list(""));

    service.getDnsRecord("a b.example.com");

    HttpRequest request = sentRequest();
    assertEquals(URI.create("https://cf.test/v4/zones/zone-1/dns_records?type=A&name=a+b.example.com"),
        request.uri());
    assertEquals(List.of("me@example.com"), request.headers().allValues("X-Auth-Email"));
    assertEquals(List.of("Bearer secret-key"), request.headers().allValues("Authorization"));
  }

  @Test
  void getDnsRecordMapsRealisticPayload() throws Exception {
    answer(list(RECORD));

    Optional<DnsRecord> record = service.getDnsRecord("home.example.com");

    assertEquals(Optional.of(new DnsRecord("rec-1", DnsRecord.Type.A, "home.example.com", "1.1.1.1", 1)), record);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"success\":true,\"errors\":[],\"result\":[]}",
      "{\"success\":true,\"errors\":[],\"result\":null}"})
  void getDnsRecordEmptyWhenNoneOrNull(String body) throws Exception {
    answer(body);

    assertEquals(Optional.empty(), service.getDnsRecord("home.example.com"));
  }

  @Test
  void getDnsRecordRefusedListThrows() throws Exception {
    answer("{\"success\":false,\"errors\":[{\"code\":7003,\"message\":\"Could not route\"}],\"result\":null}");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> service.getDnsRecord("home.example.com"));

    assertTrue(e.getMessage().contains("Cloudflare refused to list record 'home.example.com'"), e.getMessage());
    assertTrue(e.getMessage().contains("Could not route (code 7003)"), e.getMessage());
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"success\":false,\"errors\":[],\"result\":null}", "{\"success\":false}"})
  void refusedWithoutErrorDetails(String body) throws Exception {
    answer(body);

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> service.getDnsRecord("home.example.com"));

    assertTrue(e.getMessage().contains("no error details returned"), e.getMessage());
  }

  @Test
  void getDnsRecordWithSeveralRecordsThrows() throws Exception {
    answer(list(RECORD + "," + RECORD.replace("rec-1", "rec-2")));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> service.getDnsRecord("home.example.com"));

    assertTrue(e.getMessage().contains("has 2 A records"), e.getMessage());
  }

  @Test
  void updateRecordPatchesById() throws Exception {
    answer("{\"success\":true,\"errors\":[],\"result\":" + RECORD + "}");

    boolean updated = service.updateRecord(
        new DnsRecord("rec-1", DnsRecord.Type.A, "home.example.com", "2.2.2.2", 1));

    assertTrue(updated);
    HttpRequest request = sentRequest();
    assertEquals("PATCH", request.method());
    assertEquals(URI.create("https://cf.test/v4/zones/zone-1/dns_records/rec-1"), request.uri());
    assertEquals(List.of("me@example.com"), request.headers().allValues("X-Auth-Email"));
    JsonNode body = new ObjectMapper().readTree(bodyOf(request));
    assertEquals("2.2.2.2", body.get("content").asText());
    assertEquals("A", body.get("type").asText());
    assertEquals("home.example.com", body.get("name").asText());
  }

  @Test
  void updateRecordRefusedReturnsFalse() throws Exception {
    answer("{\"success\":false,\"errors\":[{\"code\":9005,\"message\":\"Content invalid\"}]}");

    assertFalse(service.updateRecord(new DnsRecord("rec-1", DnsRecord.Type.A, "home.example.com", "2.2.2.2", 1)));
  }

  private static String list(String records) {
    return "{\"success\":true,\"errors\":[],\"messages\":[],\"result\":[" + records + "],"
        + "\"result_info\":{\"page\":1,\"per_page\":100,\"count\":1,\"total_count\":1,\"total_pages\":1}}";
  }

  private void answer(String body) throws Exception {
    when(httpClient.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
        .thenReturn(response);
    when(response.statusCode()).thenReturn(200);
    when(response.body()).thenReturn(body);
  }

  private HttpRequest sentRequest() throws Exception {
    ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
    verify(httpClient).send(captor.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    return captor.getValue();
  }
}
