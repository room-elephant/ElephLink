package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomelephant.elephlink.adapters.SharedHttpClient;
import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class CfRequest {
  private static final Logger log = LoggerFactory.getLogger(CfRequest.class);

  private static final String BASE_URL = "https://api.cloudflare.com/client/v4";
  private static final ObjectMapper objectMapper = new ObjectMapper();
  private static final int UNAUTHORIZED = 401;
  private static final int FORBIDDEN = 403;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVER_ERROR = 500;

  private final Duration timeout;

  CfRequest(Duration timeout) {
    this.timeout = timeout;
  }

  <T> T get(String url, Map<String, String> headers, Class<T> clazz) {
    HttpRequest.Builder builder = HttpRequest.newBuilder()
        .GET();
    return doRequest(url, headers, builder, clazz);
  }

  <T> T patch(String url, Map<String, String> headers, Object rawBody, Class<T> clazz) {
    String body;
    try {
      body = objectMapper.writeValueAsString(rawBody);
    } catch (JsonProcessingException e) {
      throw new RequestFailedException("Could not serialize the request body for Cloudflare", e);
    }
    HttpRequest.Builder builder = HttpRequest.newBuilder()
        .method("PATCH", HttpRequest.BodyPublishers.ofString(body));
    return doRequest(url, headers, builder, clazz);
  }

  private <T> T doRequest(String url, Map<String, String> headers, HttpRequest.Builder builder, Class<T> clazz) {
    for (Map.Entry<String, String> entry : headers.entrySet()) {
      builder.header(entry.getKey(), entry.getValue());
    }
    HttpRequest request = builder
        .uri(URI.create(BASE_URL + url))
        .header("Accept", "application/json")
        .timeout(timeout)
        .build();

    HttpResponse<String> response;
    try {
      response = SharedHttpClient.getClient().send(request, HttpResponse.BodyHandlers.ofString());
    } catch (HttpTimeoutException e) {
      log.debug("Request to '{}' took more than {} milliseconds.", url, timeout.toMillis(), e);
      throw new RequestFailedException("Cloudflare did not answer '" + url + "' within " + timeout.toMillis()
          + " milliseconds.");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.debug("Interrupted while calling '{}'.", url, e);
      throw new RequestFailedException("Interrupted while calling Cloudflare at '" + url + "'.");
    } catch (Exception e) {
      log.debug("Failed to call '{}'.", url, e);
      throw new RequestFailedException("Could not reach Cloudflare at '" + url + "'", e);
    }

    int status = response.statusCode();
    if (status == TOO_MANY_REQUESTS || status >= SERVER_ERROR) {
      throw new RequestFailedException("Cloudflare answered '" + url + "' with HTTP status " + status + ".");
    }
    if (status == UNAUTHORIZED || status == FORBIDDEN) {
      throw new IllegalArgumentException("Cloudflare rejected the credentials for " + url + " (HTTP " + status + "): "
          + describeErrors(response.body()) + ". Check the token, email and zone identifier.");
    }

    try {
      return objectMapper.readValue(response.body(), clazz);
    } catch (JsonProcessingException e) {
      throw new RequestFailedException("Could not read Cloudflare's answer to '" + url + "'", e);
    }
  }

  private String describeErrors(String body) {
    try {
      return objectMapper.readValue(body, UpdateRecordResponse.class).describeErrors();
    } catch (JsonProcessingException e) {
      return "response was not JSON";
    }
  }
}
