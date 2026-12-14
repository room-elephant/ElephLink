package com.roomelephant.elephlink.infra.config.loaders;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CloudflareConfigurationLoaderTest {

  @Test
  void withoutPathUsesDefaultFileName() {
    CloudflareConfigurationLoader loader = new CloudflareConfigurationLoader(Map.<String, String>of()::get);
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> loader.load(null));

    assertTrue(e.getMessage().contains("cloudflare.yml' not found."), e.getMessage());
  }
}
