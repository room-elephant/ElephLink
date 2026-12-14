package com.roomelephant.elephlink.infra.config;

import com.roomelephant.elephlink.common.ErrorMessages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads configuration settings from environment variables.
 *
 * <p>Each variable {@code NAME} can also be given as {@code NAME_FILE}, the path of a file holding the value,
 * so that Docker and Kubernetes secrets can be used. A variable set to blank text counts as not set.</p>
 */
final class EnvironmentReader {
  private static final Logger log = LoggerFactory.getLogger(EnvironmentReader.class);
  static final String FILE_SUFFIX = "_FILE";

  private final UnaryOperator<String> env;

  EnvironmentReader(UnaryOperator<String> env) {
    this.env = env;
  }

  String requiredText(String name) {
    String value = lookup(name);
    if (value == null) {
      throw new IllegalArgumentException("'" + name + "' is required.");
    }
    return value;
  }

  /**
   * Reads a comma-separated list, skipping empty entries. Throws if the variable is missing or has no entries.
   */
  List<String> requiredList(String name) {
    return parseList(name, requiredText(name));
  }

  String text(String name, String defaultValue) {
    String value = lookup(name);
    if (value == null) {
      log.info("'{}' not set, using default of '{}'.", name, defaultValue);
      return defaultValue;
    }
    return value;
  }

  List<String> list(String name, List<String> defaultValue) {
    String value = lookup(name);
    if (value == null) {
      log.info("'{}' not set, using default of {}.", name, defaultValue);
      return defaultValue;
    }
    return parseList(name, value);
  }

  Duration seconds(String name, Duration defaultValue) {
    String value = lookup(name);
    if (value == null) {
      log.info("'{}' not set, using default of {} seconds.", name, defaultValue.toSeconds());
      return defaultValue;
    }
    long seconds;
    try {
      seconds = Long.parseLong(value);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(notPositiveSeconds(name, value), e);
    }
    if (seconds <= 0) {
      throw new IllegalArgumentException(notPositiveSeconds(name, value));
    }
    return Duration.ofSeconds(seconds);
  }

  private static String notPositiveSeconds(String name, String value) {
    return "'" + name + "' must be a positive whole number of seconds, got: " + value;
  }

  private static List<String> parseList(String name, String value) {
    List<String> values = Arrays.stream(value.split(","))
        .map(String::strip)
        .filter(entry -> !entry.isEmpty())
        .toList();
    if (values.isEmpty()) {
      throw new IllegalArgumentException("'" + name + "' must have at least one entry.");
    }
    return values;
  }

  private String lookup(String name) {
    String value = env.apply(name);
    String file = env.apply(name + FILE_SUFFIX);
    boolean hasValue = value != null && !value.isBlank();
    boolean hasFile = file != null && !file.isBlank();

    if (hasValue && hasFile) {
      throw new IllegalArgumentException(
          "Set either '" + name + "' or '" + name + FILE_SUFFIX + "', not both.");
    }
    if (hasValue) {
      return value.strip();
    }
    if (!hasFile) {
      return null;
    }
    String content;
    try {
      content = Files.readString(Path.of(file.strip()), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalArgumentException("Could not read the file '" + file.strip() + "' set in '" + name
          + FILE_SUFFIX + "': " + ErrorMessages.describe(e), e);
    }
    return content.isBlank() ? null : content.strip();
  }
}
