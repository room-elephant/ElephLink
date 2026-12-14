package com.roomelephant.elephlink.common;

/**
 * Turns an exception into a one-line message for the logs, so users see what went wrong without a stack trace.
 */
public final class ErrorMessages {
  private ErrorMessages() {
  }

  /**
   * Returns the exception's message or, when it has none (common for network errors), the first message found in
   * its causes. Falls back to the exception's type name, or to {@code "unknown error"} when given {@code null}.
   */
  public static String describe(Throwable throwable) {
    for (Throwable current = throwable; current != null; current = current.getCause()) {
      String message = current.getMessage();
      if (message != null && !message.isBlank()) {
        return message;
      }
    }
    return throwable == null ? "unknown error" : throwable.getClass().getSimpleName();
  }
}
