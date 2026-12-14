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
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> parser.parse(dir.resolve("absent.yml").toString()));

    assertTrue(e.getMessage().contains("not found."), e.getMessage());
  }

  @Test
  void emptyFileGivesNull() throws IOException {
    assertNull(parser.parse(write("")));
  }

  @Test
  void invalidYamlReportsLineAndColumn() throws IOException {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> parser.parse(write("a: b\nc: [\n")));

    assertTrue(e.getMessage().contains("is not valid YAML"), e.getMessage());
    assertTrue(e.getMessage().contains("(line 3, column 1)"), e.getMessage());
  }

  @Test
  void topLevelListRejected() throws IOException {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> parser.parse(write("- a\n- b\n")));

    assertTrue(e.getMessage().contains("must contain 'key: value' settings."), e.getMessage());
  }

  @Test
  void directoryCannotBeRead() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parser.parse(dir.toString()));

    assertTrue(e.getMessage().contains(dir.toString()), e.getMessage());
  }

  private String write(String content) throws IOException {
    return Files.writeString(dir.resolve("config.yml"), content).toString();
  }
}
