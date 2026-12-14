package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.CLOUDFLARE_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader.CloudflareProperties.EMAIL;
import static com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader.CloudflareProperties.KEY;
import static com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader.CloudflareProperties.ZONE_IDENTIFIER;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public class CloudflareConfigurationLoader extends BaseConfigurationLoader<CloudflareConfig> {
  private static final List<EnvVariable> ENV_VARIABLES = List.of(
      EnvVariable.text("ELEPHLINK_CLOUDFLARE_EMAIL", EMAIL.key()),
      EnvVariable.text("ELEPHLINK_CLOUDFLARE_KEY", KEY.key()),
      EnvVariable.text("ELEPHLINK_CLOUDFLARE_ZONE_ID", ZONE_IDENTIFIER.key()));

  public CloudflareConfigurationLoader() {
    this(System::getenv);
  }

  CloudflareConfigurationLoader(UnaryOperator<String> env) {
    super(env);
  }

  @Override
  protected CloudflareConfig convert(Map<String, Object> ymlConfig) {
    String email = getRequiredString(ymlConfig, EMAIL.key());
    String key = getRequiredString(ymlConfig, KEY.key());
    String zoneIdentifier = getRequiredString(ymlConfig, ZONE_IDENTIFIER.key());

    return new CloudflareConfig(email, key, zoneIdentifier);
  }

  @Override
  protected String getFileName() {
    return CLOUDFLARE_FILE.key();
  }

  @Override
  protected List<EnvVariable> getEnvVariables() {
    return ENV_VARIABLES;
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