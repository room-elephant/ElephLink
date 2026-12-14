package com.roomelephant.elephlink.adapters.ipservice;

import com.roomelephant.elephlink.common.ErrorMessages;
import com.roomelephant.elephlink.domain.IpService;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HttpIpService implements IpService {
  private static final Logger log = LoggerFactory.getLogger(HttpIpService.class);

  private static final Pattern ipv4Pattern = Pattern.compile("^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.?\\b){4}$");

  private final HttpClient httpClient;
  private final List<HttpRequest> requests;

  public HttpIpService(IpServiceConfig config, HttpClient httpClient) {
    this.httpClient = httpClient;
    this.requests = config.services().stream().map(service -> HttpRequest.newBuilder()
        .uri(service)
        .timeout(config.timeout())
        .GET()
        .build()).toList();
  }

  @Override
  public Optional<String> fetchCurrentIp() {
    for (HttpRequest request : requests) {
      if (Thread.currentThread().isInterrupted()) {
        return Optional.empty();
      }
      HttpResponse<String> response = request(request);

      if (response == null) {
        continue;
      }

      String ip = response.body().trim();
      if (ipv4Pattern.matcher(ip).matches()) {
        return Optional.of(ip);
      }
    }

    return Optional.empty();
  }

  private HttpResponse<String> request(HttpRequest request) {
    try {
      return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (HttpTimeoutException e) {
      log.debug("Request to '{}' took more than the defined timeout of '{}' seconds.", request.uri(),
          request.timeout().map(Duration::toSeconds).orElse(null), e);
      return null;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.debug("Interrupted while fetching current IP from {}.", request.uri(), e);
      return null;
    } catch (Exception e) {
      log.warn("Could not fetch the current IP from {}: {}", request.uri(), ErrorMessages.describe(e));
      log.debug("Failed to fetch current IP from {}.", request.uri(), e);
      return null;
    }
  }
}
