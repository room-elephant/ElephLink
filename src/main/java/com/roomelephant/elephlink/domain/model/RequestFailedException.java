package com.roomelephant.elephlink.domain.model;

public class RequestFailedException extends RuntimeException {
  public RequestFailedException(String reason) {
    super(reason);
  }

  public RequestFailedException(String reason, Exception e) {
    super(reason, e);
  }
}
