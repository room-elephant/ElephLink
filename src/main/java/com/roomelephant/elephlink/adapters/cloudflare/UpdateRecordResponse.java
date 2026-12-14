package com.roomelephant.elephlink.adapters.cloudflare;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * A Cloudflare response read only for its success flag and errors: the answer to a record update, and the body of a
 * rejected request.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record UpdateRecordResponse(
    boolean success,
    List<CfError> errors
) implements CfResponse {
}
