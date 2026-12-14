package com.roomelephant.elephlink.adapters.cloudflare.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class CloudflareConfigTest {

  @Test
  void toStringMasksSecrets() {
    String text = new CloudflareConfig("secret-key", "zone-1", Duration.ofSeconds(1)).toString();

    assertEquals("CloudflareConfig[key=*****, zoneIdentifier=*****, timeout=PT1S]", text);
    assertFalse(text.contains("secret-key"), text);
    assertFalse(text.contains("zone-1"), text);
  }
}
