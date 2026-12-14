package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Fields shared by every Cloudflare API response.
 */
interface CfResponse {
  boolean success();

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

  @JsonIgnoreProperties(ignoreUnknown = true)
  record CfError(int code, String message) {
  }
}
