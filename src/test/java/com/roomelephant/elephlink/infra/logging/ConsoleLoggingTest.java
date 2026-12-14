package com.roomelephant.elephlink.infra.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConsoleLoggingTest {

  @AfterEach
  void restoreDefaultConfiguration() throws Exception {
    LogManager.getLogManager().readConfiguration();
  }

  @ParameterizedTest
  @CsvSource({
      "ALL, ALL",
      "trace, FINEST",
      "DEBUG, FINE",
      "INFO, INFO",
      "' warn ', WARNING",
      "ERROR, SEVERE",
      "OFF, OFF",
      "verbose, INFO"
  })
  void mapsSlf4jLevelNames(String name, String julLevel) {
    assertEquals(Level.parse(julLevel), ConsoleLogging.level(name));
  }

  @Test
  void missingLevelIsInfo() {
    assertEquals(Level.INFO, ConsoleLogging.level(null));
  }

  @Test
  void debugAppliesOnlyToElephLink() {
    ConsoleLogging.configure("DEBUG");

    assertEquals(Level.FINE, Logger.getLogger("com.roomelephant").getLevel());
    assertEquals(Level.INFO, Logger.getLogger("").getLevel());
  }

  @Test
  void stricterLevelAppliesToEverything() {
    ConsoleLogging.configure("ERROR");

    assertEquals(Level.SEVERE, Logger.getLogger("com.roomelephant").getLevel());
    assertEquals(Level.SEVERE, Logger.getLogger("").getLevel());
  }

  @Test
  void configureLeavesOneConsoleHandler() {
    ConsoleLogging.configure("INFO");

    Handler[] handlers = Logger.getLogger("").getHandlers();
    assertEquals(1, handlers.length);
    assertInstanceOf(FlushingStreamHandler.class, handlers[0]);
    assertInstanceOf(ConsoleFormatter.class, handlers[0].getFormatter());
  }
}
