package com.roomelephant.elephlink.infra.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConsoleFormatterTest {
  private final ConsoleFormatter formatter = new ConsoleFormatter();

  @Test
  void formatsDateThreadLevelLoggerAndMessage() {
    Instant instant = Instant.parse("2026-01-02T03:04:05Z");
    LogRecord logRecord = new LogRecord(Level.INFO, "Current external IP address is 1.1.1.1.");
    logRecord.setInstant(instant);
    logRecord.setLoggerName("com.roomelephant.elephlink.domain.DnsSync");

    String date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(instant);
    String expected = date + " [" + Thread.currentThread().getName() + "] \u001B[34mINFO \u001B[0;39m"
        + " \u001B[36mc.r.e.d.DnsSync\u001B[0;39m - Current external IP address is 1.1.1.1."
        + System.lineSeparator();
    assertEquals(expected, formatter.format(logRecord));
  }

  @Test
  void appendsTheStackTrace() {
    LogRecord logRecord = new LogRecord(Level.FINE, "Failed to call 'x'.");
    logRecord.setLoggerName("Main");
    logRecord.setThrown(new IllegalStateException("boom"));

    String line = formatter.format(logRecord);

    assertTrue(line.contains("DEBUG \u001B[36mMain\u001B[0;39m - Failed to call 'x'."), line);
    assertTrue(line.contains("java.lang.IllegalStateException: boom"), line);
    assertTrue(line.contains("at com.roomelephant.elephlink.infra.logging.ConsoleFormatterTest"), line);
  }

  @ParameterizedTest
  @CsvSource({
      "SEVERE, '\u001B[1;31mERROR\u001B[0;39m'",
      "WARNING, '\u001B[31mWARN \u001B[0;39m'",
      "INFO, '\u001B[34mINFO \u001B[0;39m'",
      "CONFIG, DEBUG",
      "FINE, DEBUG",
      "FINER, TRACE",
      "FINEST, TRACE"
  })
  void namesLevelsTheSlf4jWay(String julLevel, String expected) {
    assertEquals(expected, ConsoleFormatter.colouredLevel(Level.parse(julLevel)));
  }

  @ParameterizedTest
  @CsvSource({
      "com.roomelephant.elephlink.domain.DnsSync, c.r.e.d.DnsSync",
      "Main, Main",
      "a..B, a..B"
  })
  void cutsPackagesToTheirFirstLetter(String loggerName, String expected) {
    assertEquals(expected, ConsoleFormatter.shortName(loggerName));
  }

  @Test
  void missingLoggerNameIsEmpty() {
    assertEquals("", ConsoleFormatter.shortName(null));
  }
}
