package com.roomelephant.elephlink.infra.config.loaders;

/**
 * An environment variable that can set one configuration file setting.
 *
 * @param name the environment variable, e.g. {@code ELEPHLINK_CLOUDFLARE_KEY}
 * @param key  the setting it replaces in the configuration file
 * @param type how its text is turned into a setting value
 */
record EnvVariable(String name, String key, Type type) {

  enum Type {
    /** Kept as text. */
    TEXT,
    /** Comma-separated values, read as a list. */
    LIST,
    /** A whole number of seconds. */
    SECONDS
  }

  static EnvVariable text(String name, String key) {
    return new EnvVariable(name, key, Type.TEXT);
  }

  static EnvVariable list(String name, String key) {
    return new EnvVariable(name, key, Type.LIST);
  }

  static EnvVariable seconds(String name, String key) {
    return new EnvVariable(name, key, Type.SECONDS);
  }
}
