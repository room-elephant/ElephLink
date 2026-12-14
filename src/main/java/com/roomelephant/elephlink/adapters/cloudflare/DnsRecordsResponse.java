package com.roomelephant.elephlink.adapters.cloudflare;

import io.avaje.jsonb.Json;
import java.util.List;

@Json
public record DnsRecordsResponse(
    boolean success,
    List<CfError> errors,
    List<RecordResponse> result
) implements CfResponse {

  public record RecordResponse(
      String id,
      String name,
      String content
  ) {
  }
}
