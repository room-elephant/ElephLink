package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * A Cloudflare response read only for its success flag and errors.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record UpdateRecordResponse(
    boolean success,
    List<CfError> errors
) implements CfResponse {
}
