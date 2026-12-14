package com.roomelephant.elephlink.adapters.cloudflare.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CloudflareConfigTest {

  @Test
  void toStringMasksSecrets() {
    String text = new CloudflareConfig("me@example.com", "secret-key", "zone-1").toString();

    assertTrue(text.contains("me@example.com"), text);
    assertFalse(text.contains("secret-key"), text);
    assertFalse(text.contains("zone-1"), text);
  }
}
