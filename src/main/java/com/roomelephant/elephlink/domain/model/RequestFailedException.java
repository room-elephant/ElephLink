package com.roomelephant.elephlink.domain.model;

import com.roomelephant.elephlink.common.ErrorMessages;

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
