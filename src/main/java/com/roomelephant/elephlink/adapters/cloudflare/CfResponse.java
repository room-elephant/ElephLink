package com.roomelephant.elephlink.adapters.cloudflare;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Fields shared by every Cloudflare API response.
 */
public interface CfResponse {
  /**
   * Whether Cloudflare carried out the request.
   */
  boolean success();

  /**
   * The reasons Cloudflare gave for refusing the request, or null if it sent none.
   */
  List<CfError> errors();

  /**
   * Cloudflare's error messages joined into one line, or a generic text if there are none.
   */
  default String describeErrors() {
    List<CfError> errors = errors();
    if (errors == null || errors.isEmpty()) {
      return "no error details returned";
    }
    return errors.stream()
        .map(error -> error.message() + " (code " + error.code() + ")")
        .collect(Collectors.joining("; "));
  }

  public record CfError(int code, String message) {
  }
}
