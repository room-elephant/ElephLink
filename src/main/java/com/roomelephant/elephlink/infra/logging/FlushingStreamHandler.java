package com.roomelephant.elephlink.infra.logging;

import java.io.OutputStream;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.StreamHandler;

/**
 * Writes each record to the stream straight away, and never closes the stream, which belongs to the caller.
 */
class FlushingStreamHandler extends StreamHandler {

  FlushingStreamHandler(OutputStream out, Formatter formatter) {
    super(out, formatter);
    setLevel(Level.ALL);
  }

  @Override
  public synchronized void publish(LogRecord logRecord) {
    super.publish(logRecord);
    flush();
  }

  @Override
  public synchronized void close() {
    flush();
  }
}
