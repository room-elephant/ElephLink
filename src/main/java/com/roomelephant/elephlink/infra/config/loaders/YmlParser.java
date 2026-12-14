package com.roomelephant.elephlink.infra.config.loaders;

import com.roomelephant.elephlink.domain.model.ErrorMessages;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

class YmlParser {

  /**
   * Reads a YAML file whose top level is a mapping. Returns null for an empty file.
   */
  @SuppressWarnings("unchecked")
  Map<String, Object> parse(String fileName) {
    Object loaded;
    try (FileInputStream fis = new FileInputStream(Path.of(fileName).toFile())) {
      LoadSettings settings = LoadSettings.builder().build();
      loaded = new Load(settings).loadFromInputStream(fis);
    } catch (FileNotFoundException e) {
      throw new IllegalArgumentException("File '" + fileName + "' not found.", e);
    } catch (IOException e) {
      throw new IllegalArgumentException("Could not read the file '" + fileName + "': " + ErrorMessages.describe(e), e);
    } catch (MarkedYamlEngineException e) {
      String where = e.getProblemMark()
          .map(mark -> " (line " + (mark.getLine() + 1) + ", column " + (mark.getColumn() + 1) + ")")
          .orElse("");
      throw new IllegalArgumentException("File '" + fileName + "' is not valid YAML: " + e.getProblem() + where + ".", e);
    } catch (YamlEngineException e) {
      throw new IllegalArgumentException("File '" + fileName + "' is not valid YAML: " + ErrorMessages.describe(e), e);
    }

    return switch (loaded) {
      case null -> null;
      case Map<?, ?> settings -> (Map<String, Object>) settings;
      default -> throw new IllegalArgumentException("File '" + fileName + "' must contain 'key: value' settings.");
    };
  }
}
