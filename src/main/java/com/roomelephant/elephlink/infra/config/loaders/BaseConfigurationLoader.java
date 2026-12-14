package com.roomelephant.elephlink.infra.config.loaders;

import com.roomelephant.elephlink.infra.ConfigLoader;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

abstract class BaseConfigurationLoader<T> implements ConfigLoader<T> {
  private static final Logger log = LoggerFactory.getLogger(BaseConfigurationLoader.class);

  private static final Duration DEFAULT_TIMEOUT = Duration.ofMillis(1000);

  private final YmlParser ymlLoader;

  protected BaseConfigurationLoader() {
    this.ymlLoader = new YmlParser();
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
      } catch (URISyntaxException e) {
        configPath = fileNamePath;
      }
    }

    Map<String, Object> ymlConfig = ymlLoader.parse(configPath.toString());

    if (ymlConfig == null) {
      throw new IllegalArgumentException("No configurations found in file '" + configPath + "'.");
    }

    T config;
    try {
      config = convert(ymlConfig);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("In '" + configPath + "': " + e.getMessage(), e);
    }
    log.debug("Loaded configuration file '{}': {}", configPath, config);
    return config;
  }

  protected abstract T convert(Map<String, Object> ymlConfig);

  protected abstract String getFileName();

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
    Object raw = ymlConfig.get(key);
    if (raw == null || (raw instanceof String text && text.isBlank())) {
      throw new IllegalArgumentException("'" + key + "' is required.");
    }
    if (!(raw instanceof String text)) {
      throw new IllegalArgumentException("'" + key + "' must be a text value. Put it in quotes.");
    }
    return text;
  }

  protected static Duration getDuration(Map<String, Object> ymlConfig, String key) {
    Object raw = ymlConfig.get(key);
    if (raw == null) {
      log.info("'{}' not set, using default of {} ms.", key, DEFAULT_TIMEOUT.toMillis());
      return DEFAULT_TIMEOUT;
    }
    if (!(raw instanceof Integer || raw instanceof Long) || ((Number) raw).longValue() <= 0) {
      throw new IllegalArgumentException(
          "'" + key + "' must be a positive whole number of milliseconds, got: " + raw);
    }
    return Duration.ofMillis(((Number) raw).longValue());
  }
}
