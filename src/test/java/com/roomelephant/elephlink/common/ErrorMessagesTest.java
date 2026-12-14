package com.roomelephant.elephlink.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class ErrorMessagesTest {

  @Test
  void usesOwnMessage() {
    assertEquals("own", ErrorMessages.describe(new IllegalStateException("own", new IOException("cause"))));
  }

  @Test
  void fallsBackToCauseMessage() {
    assertEquals("boom", ErrorMessages.describe(new RuntimeException(null, new IOException("boom"))));
  }

  @Test
  void blankMessageSkipped() {
    assertEquals("boom", ErrorMessages.describe(new RuntimeException("  ", new IOException("boom"))));
  }

  @Test
  void fallsBackToTypeName() {
    assertEquals("IllegalStateException", ErrorMessages.describe(new IllegalStateException()));
  }

  @Test
  void nullGivesUnknown() {
    assertEquals("unknown error", ErrorMessages.describe(null));
  }

  @Test
  void requestFailedIncludesCause() {
    assertEquals("x: y", new RequestFailedException("x", new IOException("y")).getMessage());
  }
}
