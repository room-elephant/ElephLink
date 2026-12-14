package com.roomelephant.elephlink.infra.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ConfigurationPropertiesTest {

  @Test
  void commandLineFlagsMatchEntrypointAndReadme() {
    assertEquals("cloudflare-file", ConfigurationProperties.CLOUDFLARE_CONFIGURATION_FILE.key());
    assertEquals("dns-records-file", ConfigurationProperties.RECORDS_CONFIGURATION_FILE.key());
    assertEquals("ip-service-file", ConfigurationProperties.IP_LIST_CONFIGURATION_FILE.key());
  }
}
