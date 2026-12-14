package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
record TokenVerifyResponse(
    boolean success,
    List<CfError> errors,
    Result result
) implements CfResponse {

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Result(Status status) {
  }

  enum Status {
    @JsonProperty("active")
    ACTIVE,
    @JsonProperty("disabled")
    DISABLED,
    @JsonProperty("expired")
    EXPIRED
  }
}
