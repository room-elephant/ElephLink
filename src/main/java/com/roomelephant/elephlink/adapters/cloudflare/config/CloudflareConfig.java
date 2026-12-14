package com.roomelephant.elephlink.adapters.cloudflare.config;

import java.time.Duration;

public record CloudflareConfig(
    String key,
    String zoneIdentifier,
    Duration timeout
) {
  @Override
  public String toString() {
    return "CloudflareConfig[key=*****, zoneIdentifier=*****, timeout=" + timeout + "]";
  }
}
