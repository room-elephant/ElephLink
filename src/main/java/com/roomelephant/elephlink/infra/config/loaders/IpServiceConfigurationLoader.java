package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.IP_SERVICES_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader.IpServicesProperties.IP_SERVICES;
import static com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader.IpServicesProperties.TIMEOUT;

import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.time.Duration;
import java.util.Map;

public class IpServiceConfigurationLoader extends BaseConfigurationLoader<IpServiceConfig> {
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1);

  @Override
  protected IpServiceConfig convert(Map<String, Object> ymlConfig) {
    return new IpServiceConfig(
        getRequiredStringList(ymlConfig, IP_SERVICES.key()),
        getDuration(ymlConfig, TIMEOUT.key(), DEFAULT_TIMEOUT));

  }

  @Override
  protected String getFileName() {
    return IP_SERVICES_FILE.key();
  }

  public enum IpServicesProperties {
    IP_SERVICES("services"),
    TIMEOUT("timeout-in-seconds"),
    ;

    private final String key;

    IpServicesProperties(String key) {
      this.key = key;
    }

    public String key() {
      return key;
    }
  }
}
