package com.roomelephant.elephlink.adapters.cloudflare;

import io.avaje.jsonb.Json;
import java.util.List;

/**
 * A Cloudflare response read only for its success flag and errors: the answer to a record update, and the body of a
 * rejected request.
 */
@Json
public record UpdateRecordResponse(
    boolean success,
    List<CfError> errors
) implements CfResponse {
}
