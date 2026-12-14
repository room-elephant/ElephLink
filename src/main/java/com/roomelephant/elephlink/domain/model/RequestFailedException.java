package com.roomelephant.elephlink.domain.model;

import com.roomelephant.elephlink.common.ErrorMessages;

/**
 * A request to an external service failed in a way that may pass on a later attempt: the service could not be
 * reached, did not answer in time, answered with HTTP 429 or 5xx, or sent an answer that could not be read.
 * The startup check is retried on it; any other exception stops the startup.
 */
public class RequestFailedException extends RuntimeException {
  public RequestFailedException(String reason) {
    super(reason);
  }

  /**
   * Adds the cause's description to the reason, so the message alone says what went wrong.
   */
  public RequestFailedException(String reason, Exception e) {
    super(reason + ": " + ErrorMessages.describe(e), e);
  }
}
