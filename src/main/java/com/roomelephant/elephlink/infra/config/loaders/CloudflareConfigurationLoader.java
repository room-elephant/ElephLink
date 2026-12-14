package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.CLOUDFLARE_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader.CloudflareProperties.EMAIL;
import static com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader.CloudflareProperties.KEY;
import static com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader.CloudflareProperties.ZONE_IDENTIFIER;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import java.util.Map;

public class CloudflareConfigurationLoader extends BaseConfigurationLoader<CloudflareConfig> {

  @Override
  protected CloudflareConfig convert(Map<String, Object> ymlConfig) {
    String email = getRequiredString(ymlConfig, EMAIL.key());
    String key = getRequiredString(ymlConfig, KEY.key());
    String zoneIdentifier = getRequiredString(ymlConfig, ZONE_IDENTIFIER.key());

    return CloudflareConfig.builder()
        .email(email)
        .key(key)
        .zoneIdentifier(zoneIdentifier)
        .build();
  }

  @Override
  protected String getFileName() {
    return CLOUDFLARE_FILE.key();
  }

  enum CloudflareProperties {
    EMAIL("email"),
    KEY("key"),
    ZONE_IDENTIFIER("zoneIdentifier");

    private final String key;

    CloudflareProperties(String key) {
      this.key = key;
    }

    public String key() {
      return key;
    }
  }
}