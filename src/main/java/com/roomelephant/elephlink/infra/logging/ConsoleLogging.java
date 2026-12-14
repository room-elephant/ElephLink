package com.roomelephant.elephlink.infra.logging;

import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/**
 * Sends all {@code java.util.logging} records to standard output, one line each, at a level named the SLF4J way.
 */
public final class ConsoleLogging {
  private static final Logger APPLICATION = Logger.getLogger("com.roomelephant");

  private ConsoleLogging() {
  }

  /**
   * Replaces the default configuration: ElephLink writes records at {@code levelName} or above, and other code, such
   * as the JDK, never goes below INFO.
   *
   * @param levelName TRACE, DEBUG, INFO, WARN, ERROR, ALL or OFF, in any case; INFO when null or unknown
   */
  @SuppressWarnings("java:S106")
  public static void configure(String levelName) {
    LogManager.getLogManager().reset();
    Level level = level(levelName);
    Logger root = Logger.getLogger("");
    root.setLevel(level.intValue() > Level.INFO.intValue() ? level : Level.INFO);
    APPLICATION.setLevel(level);
    root.addHandler(new FlushingStreamHandler(System.out, new ConsoleFormatter()));
  }

  static Level level(String levelName) {
    if (levelName == null) {
      return Level.INFO;
    }
    return switch (levelName.trim().toUpperCase(Locale.ROOT)) {
      case "ALL" -> Level.ALL;
      case "TRACE" -> Level.FINEST;
      case "DEBUG" -> Level.FINE;
      case "WARN" -> Level.WARNING;
      case "ERROR" -> Level.SEVERE;
      case "OFF" -> Level.OFF;
      default -> Level.INFO;
    };
  }
}
