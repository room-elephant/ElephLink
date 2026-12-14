package com.roomelephant.elephlink.infra.config.loaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class YmlParserTest {
  @TempDir
  Path dir;

  private final YmlParser parser = new YmlParser();

  @Test
  void parsesSettings() throws IOException {
    assertEquals(Map.of("a", "b", "n", 1), parser.parse(write("a: b\nn: 1\n")));
  }

  @Test
  void missingFile() {
    String path = dir.resolve("absent.yml").toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parser.parse(path));

    assertTrue(e.getMessage().contains("not found."), e.getMessage());
  }

  @Test
  void emptyFileGivesNull() throws IOException {
    assertNull(parser.parse(write("")));
  }

  @Test
  void invalidYamlReportsLineAndColumn() throws IOException {
    String path = write("a: b\nc: [\n");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parser.parse(path));

    assertTrue(e.getMessage().contains("is not valid YAML"), e.getMessage());
    assertTrue(e.getMessage().contains("(line 3, column 1)"), e.getMessage());
  }

  @Test
  void topLevelListRejected() throws IOException {
    String path = write("- a\n- b\n");
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parser.parse(path));

    assertTrue(e.getMessage().contains("must contain 'key: value' settings."), e.getMessage());
  }

  @Test
  void directoryCannotBeRead() {
    String path = dir.toString();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parser.parse(path));

    assertTrue(e.getMessage().contains(path), e.getMessage());
  }

  private String write(String content) throws IOException {
    return Files.writeString(dir.resolve("config.yml"), content).toString();
  }
}
