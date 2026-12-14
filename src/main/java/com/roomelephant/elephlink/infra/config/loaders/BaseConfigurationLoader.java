package com.roomelephant.elephlink.infra.config.loaders;

import com.roomelephant.elephlink.infra.ConfigLoader;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

abstract class BaseConfigurationLoader<T> implements ConfigLoader<T> {
  private static final Logger log = LoggerFactory.getLogger(BaseConfigurationLoader.class);

  private final YmlParser ymlLoader;
  private final EnvOverrides envOverrides;

  protected BaseConfigurationLoader(UnaryOperator<String> env) {
    this.ymlLoader = new YmlParser();
    this.envOverrides = new EnvOverrides(env);
  }

  @Override
  public T load(String fileName) {
    String path = fileName == null || fileName.isBlank() ? getFileName() : fileName;

    Path configPath;
    Path fileNamePath = Paths.get(path);
    if (fileNamePath.isAbsolute()) {
      configPath = fileNamePath;
    } else {
      try {
        Path jarDir = Paths.get(getClass().getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
        configPath = jarDir.resolve(path);
      } catch (URISyntaxException _) {
        configPath = fileNamePath;
      }
    }

    Map<String, Object> envConfig = envOverrides.read(getEnvVariables());
    boolean useFile = envConfig.isEmpty() || Files.exists(configPath);
    String source = sourceDescription(configPath, useFile, !envConfig.isEmpty());

    Map<String, Object> mergedConfig = new HashMap<>();
    if (useFile) {
      Map<String, Object> ymlConfig = ymlLoader.parse(configPath.toString());
      if (ymlConfig == null && envConfig.isEmpty()) {
        throw new IllegalArgumentException("No configurations found in file '" + configPath + "'.");
      }
      if (ymlConfig != null) {
        mergedConfig.putAll(ymlConfig);
      }
    }
    mergedConfig.putAll(envConfig);

    T config;
    try {
      config = convert(mergedConfig);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("In " + source + ": " + e.getMessage() + envHint(e.getMessage()), e);
    }
    log.debug("Loaded configuration from {}: {}", source, config);
    return config;
  }

  private String envHint(String message) {
    return getEnvVariables().stream()
        .filter(variable -> message.startsWith("'" + variable.key() + "'"))
        .findFirst()
        .map(variable -> " Set it in the file or with the '" + variable.name() + "' environment variable.")
        .orElse("");
  }

  private static String sourceDescription(Path configPath, boolean fromFile, boolean fromEnv) {
    if (fromFile && fromEnv) {
      return "'" + configPath + "' and environment variables";
    }
    return fromFile ? "'" + configPath + "'" : "environment variables";
  }

  protected abstract T convert(Map<String, Object> ymlConfig);

  protected abstract String getFileName();

  /**
   * The environment variables that can set this configuration. They take precedence over the file.
   */
  protected abstract List<EnvVariable> getEnvVariables();

  /**
   * Reads a setting that is either one text value or a list of them, and requires at least one entry.
   */
  protected static List<String> getRequiredStringList(Map<String, Object> ymlConfig, String key) {
    Object raw = ymlConfig.get(key);
    List<?> values = switch (raw) {
      case List<?> list -> list;
      case String text -> List.of(text);
      case null -> throw new IllegalArgumentException("'" + key + "' is required.");
      default -> throw new IllegalArgumentException("'" + key + "' must be a text value or a list of them, got: " + raw);
    };

    List<String> result = new ArrayList<>();
    for (Object value : values) {
      if (!(value instanceof String text) || text.isBlank()) {
        throw new IllegalArgumentException("'" + key + "' must only contain text values, got: " + value);
      }
      result.add(text);
    }
    if (result.isEmpty()) {
      throw new IllegalArgumentException("'" + key + "' must have at least one entry.");
    }
    return List.copyOf(result);
  }

  protected static String getRequiredString(Map<String, Object> ymlConfig, String key) {
    return switch (ymlConfig.get(key)) {
      case null -> throw new IllegalArgumentException("'" + key + "' is required.");
      case String text when text.isBlank() -> throw new IllegalArgumentException("'" + key + "' is required.");
      case String text -> text;
      default -> throw new IllegalArgumentException("'" + key + "' must be a text value. Put it in quotes.");
    };
  }

  protected static Duration getDuration(Map<String, Object> ymlConfig, String key, Duration defaultValue) {
    Object raw = ymlConfig.get(key);
    if (raw == null) {
      log.info("'{}' not set, using default of {} seconds.", key, defaultValue.toSeconds());
      return defaultValue;
    }
    return switch (raw) {
      case Integer seconds when seconds > 0 -> Duration.ofSeconds(seconds);
      case Long seconds when seconds > 0 -> Duration.ofSeconds(seconds);
      default -> throw new IllegalArgumentException(
          "'" + key + "' must be a positive whole number of seconds, got: " + raw);
    };
  }
}
