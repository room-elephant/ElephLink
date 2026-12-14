package com.roomelephant.elephlink.infra.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;

class FlushingStreamHandlerTest {
  private static final Formatter MESSAGE_ONLY = new Formatter() {
    @Override
    public String format(LogRecord logRecord) {
      return logRecord.getMessage() + "\n";
    }
  };

  @Test
  void writesEachRecordStraightAway() {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    FlushingStreamHandler handler = new FlushingStreamHandler(out, MESSAGE_ONLY);

    handler.publish(new LogRecord(Level.FINEST, "first"));

    assertEquals("first\n", out.toString(StandardCharsets.UTF_8));
  }

  @Test
  void closeLeavesTheStreamOpen() {
    CloseCountingStream out = new CloseCountingStream();
    FlushingStreamHandler handler = new FlushingStreamHandler(out, MESSAGE_ONLY);
    handler.publish(new LogRecord(Level.INFO, "before"));

    handler.close();
    handler.publish(new LogRecord(Level.INFO, "after"));

    assertEquals(0, out.closes);
    assertEquals("before\nafter\n", out.toString(StandardCharsets.UTF_8));
  }

  @Test
  void acceptsEveryLevel() {
    FlushingStreamHandler handler = new FlushingStreamHandler(OutputStream.nullOutputStream(), MESSAGE_ONLY);

    assertEquals(Level.ALL, handler.getLevel());
  }

  private static final class CloseCountingStream extends ByteArrayOutputStream {
    private int closes;

    @Override
    public void close() throws IOException {
      closes++;
      super.close();
    }
  }
}
