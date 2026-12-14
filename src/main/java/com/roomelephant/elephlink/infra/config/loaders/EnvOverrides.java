package com.roomelephant.elephlink.infra.config.loaders;

import com.roomelephant.elephlink.domain.model.ErrorMessages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Reads configuration settings from environment variables.
 *
 * <p>Each variable {@code NAME} can also be given as {@code NAME_FILE}, the path of a file holding the value,
 * so that Docker and Kubernetes secrets can be used.</p>
 */
final class EnvOverrides {
  static final String FILE_SUFFIX = "_FILE";

  private final UnaryOperator<String> env;

  EnvOverrides(UnaryOperator<String> env) {
    this.env = env;
  }

  /**
   * Returns the settings set through the environment, by configuration file key. Variables that are not set,
   * or set to blank text, are left out.
   *
   * @throws IllegalArgumentException if a variable holds a value of the wrong type, both {@code NAME} and
   *                                  {@code NAME_FILE} are set, or the {@code NAME_FILE} file can't be read
   */
  Map<String, Object> read(List<EnvVariable> variables) {
    Map<String, Object> values = new LinkedHashMap<>();
    for (EnvVariable variable : variables) {
      String text = lookup(variable.name());
      if (text != null && !text.isBlank()) {
        values.put(variable.key(), convert(variable, text.strip()));
      }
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
    if (!hasFile) {
      return value;
    }
    try {
      return Files.readString(Path.of(file.strip()), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalArgumentException("Could not read the file '" + file.strip() + "' set in '" + name
          + FILE_SUFFIX + "': " + ErrorMessages.describe(e), e);
    }
  }

  private static Object convert(EnvVariable variable, String text) {
    return switch (variable.type()) {
      case TEXT -> text;
      case LIST -> Arrays.stream(text.split(","))
          .map(String::strip)
          .filter(entry -> !entry.isEmpty())
          .toList();
      case SECONDS -> {
        try {
          yield Long.parseLong(text);
        } catch (NumberFormatException e) {
          throw new IllegalArgumentException(
              "'" + variable.name() + "' must be a positive whole number of seconds, got: " + text, e);
        }
      }
    };
  }
}
