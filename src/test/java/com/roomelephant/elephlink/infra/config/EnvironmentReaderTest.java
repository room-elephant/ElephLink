package com.roomelephant.elephlink.infra.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EnvironmentReaderTest {
  private static final Duration DEFAULT = Duration.ofSeconds(5);

  @TempDir
  Path dir;

  @Test
  void textIsStripped() {
    assertEquals("value", reader(Map.of("NAME", "  value \n")).requiredText("NAME"));
  }

  @Test
  void missingTextIsRequired() {
    EnvironmentReader reader = reader(Map.of());

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredText("NAME"));

    assertEquals("'NAME' is required.", e.getMessage());
  }

  @Test
  void blankTextCountsAsMissing() {
    EnvironmentReader reader = reader(Map.of("NAME", "  "));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredText("NAME"));

    assertEquals("'NAME' is required.", e.getMessage());
  }

  @Test
  void blankFileVariableCountsAsMissing() {
    EnvironmentReader reader = reader(Map.of("NAME_FILE", "  "));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredText("NAME"));

    assertEquals("'NAME' is required.", e.getMessage());
  }

  @Test
  void textFallsBackToDefault() {
    assertEquals("x", reader(Map.of()).text("NAME", "x"));
  }

  @Test
  void textOverridesDefault() {
    assertEquals("value", reader(Map.of("NAME", " value ")).text("NAME", "x"));
  }

  @Test
  void listSkipsEmptyEntries() {
    assertEquals(List.of("a", "b"), reader(Map.of("NAME", " a,, b ,")).requiredList("NAME"));
  }

  @Test
  void listWithOnlySeparatorsIsRejected() {
    EnvironmentReader reader = reader(Map.of("NAME", ", ,"));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredList("NAME"));

    assertEquals("'NAME' must have at least one entry.", e.getMessage());
  }

  @Test
  void listFallsBackToDefault() {
    assertEquals(List.of("x"), reader(Map.of()).list("NAME", List.of("x")));
  }

  @Test
  void listOverridesDefault() {
    assertEquals(List.of("a", "b"), reader(Map.of("NAME", "a,b")).list("NAME", List.of("x")));
  }

  @Test
  void secondsParsed() {
    assertEquals(Duration.ofSeconds(3_000_000_000L),
        reader(Map.of("NAME", "3000000000")).seconds("NAME", DEFAULT));
  }

  @Test
  void secondsFallBackToDefault() {
    assertEquals(DEFAULT, reader(Map.of()).seconds("NAME", DEFAULT));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "1s", "1.5"})
  void invalidSecondsAreRejected(String value) {
    EnvironmentReader reader = reader(Map.of("NAME", value));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.seconds("NAME", DEFAULT));

    assertEquals("'NAME' must be a positive whole number of seconds, got: " + value, e.getMessage());
  }

  @Test
  void valueIsReadFromFile() throws IOException {
    Path secret = Files.writeString(dir.resolve("secret"), "secret-key\n");

    assertEquals("secret-key", reader(Map.of("NAME_FILE", secret.toString())).requiredText("NAME"));
  }

  @Test
  void emptyFileCountsAsMissing() throws IOException {
    Path secret = Files.writeString(dir.resolve("secret"), "\n");
    EnvironmentReader reader = reader(Map.of("NAME_FILE", secret.toString()));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredText("NAME"));

    assertEquals("'NAME' is required.", e.getMessage());
  }

  @Test
  void valueAndFileTogetherIsAnError() throws IOException {
    Path secret = Files.writeString(dir.resolve("secret"), "secret-key");
    EnvironmentReader reader = reader(Map.of("NAME", "value", "NAME_FILE", secret.toString()));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredText("NAME"));

    assertEquals("Set either 'NAME' or 'NAME_FILE', not both.", e.getMessage());
  }

  @Test
  void unreadableFileIsAnError() {
    EnvironmentReader reader = reader(Map.of("NAME_FILE", dir.resolve("absent").toString()));

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.requiredText("NAME"));

    assertTrue(e.getMessage().startsWith("Could not read the file '"), e.getMessage());
    assertTrue(e.getMessage().contains("set in 'NAME_FILE'"), e.getMessage());
  }

  private static EnvironmentReader reader(Map<String, String> env) {
    return new EnvironmentReader(env::get);
  }
}
