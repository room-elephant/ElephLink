package com.roomelephant.elephlink.adapters.cloudflare.config;

public record CloudflareConfig(
    String key,
    String zoneIdentifier
) {
  @Override
  public String toString() {
    return "CloudflareConfig[key=*****, zoneIdentifier=*****]";
  }
}
