package com.roomelephant.elephlink.infra.logging;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;

/**
 * Formats a record as {@code date [thread] LEVEL logger - message}, with the level and logger in ANSI colours, the
 * level named the SLF4J way and the logger's packages cut to their first letter.
 */
class ConsoleFormatter extends Formatter {
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
  private static final String BOLD_RED = "\u001B[1;31m";
  private static final String RED = "\u001B[31m";
  private static final String BLUE = "\u001B[34m";
  private static final String CYAN = "\u001B[36m";
  private static final String RESET = "\u001B[0;39m";

  @Override
  public String format(LogRecord logRecord) {
    StringBuilder line = new StringBuilder()
        .append(TIME.format(logRecord.getInstant()))
        .append(" [").append(Thread.currentThread().getName()).append("] ")
        .append(colouredLevel(logRecord.getLevel()))
        .append(' ').append(CYAN).append(shortName(logRecord.getLoggerName())).append(RESET)
        .append(" - ").append(formatMessage(logRecord))
        .append(System.lineSeparator());
    if (logRecord.getThrown() != null) {
      StringWriter trace = new StringWriter();
      logRecord.getThrown().printStackTrace(new PrintWriter(trace));
      line.append(trace);
    }
    return line.toString();
  }

  static String colouredLevel(Level level) {
    int value = level.intValue();
    if (value >= Level.SEVERE.intValue()) {
      return BOLD_RED + "ERROR" + RESET;
    }
    if (value >= Level.WARNING.intValue()) {
      return RED + "WARN " + RESET;
    }
    if (value >= Level.INFO.intValue()) {
      return BLUE + "INFO " + RESET;
    }
    if (value >= Level.FINE.intValue()) {
      return "DEBUG";
    }
    return "TRACE";
  }

  static String shortName(String loggerName) {
    if (loggerName == null) {
      return "";
    }
    String[] parts = loggerName.split("\\.");
    StringBuilder name = new StringBuilder();
    for (int i = 0; i < parts.length - 1; i++) {
      if (!parts[i].isEmpty()) {
        name.append(parts[i].charAt(0));
      }
      name.append('.');
    }
    return name.append(parts[parts.length - 1]).toString();
  }
}
