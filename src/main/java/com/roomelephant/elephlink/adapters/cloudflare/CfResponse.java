package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Fields shared by every Cloudflare API response.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@ToString
@Getter
@Setter
class CfResponse {
  private boolean success;
  private List<CfError> errors;

  /**
   * Cloudflare's error messages joined into one line, or a generic text if there are none.
   */
  String describeErrors() {
    if (errors == null || errors.isEmpty()) {
      return "no error details returned";
    }
    return errors.stream()
        .map(error -> error.getMessage() + " (code " + error.getCode() + ")")
        .collect(Collectors.joining("; "));
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  @ToString
  @Getter
  @Setter
  static class CfError {
    private int code;
    private String message;
  }
}
