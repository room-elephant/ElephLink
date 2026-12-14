package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
record DnsRecordsResponse(
    boolean success,
    List<CfError> errors,
    List<RecordResponse> result
) implements CfResponse {

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RecordResponse(
      String id,
      DnsRecordType type,
      String name,
      String content,
      int ttl
  ) {
  }

  enum DnsRecordType { A }
}
