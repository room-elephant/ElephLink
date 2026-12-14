package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.IP_SERVICES_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader.IpServicesProperties.IP_SERVICES;
import static com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader.IpServicesProperties.TIMEOUT;

import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.util.Map;

public class IpServiceConfigurationLoader extends BaseConfigurationLoader<IpServiceConfig> {

  @Override
  protected IpServiceConfig convert(Map<String, Object> ymlConfig) {
    return IpServiceConfig.builder()
        .services(getRequiredStringList(ymlConfig, IP_SERVICES.key()))
        .timeout(getDuration(ymlConfig, TIMEOUT.key()))
        .build();

  }

  @Override
  protected String getFileName() {
    return IP_SERVICES_FILE.key();
  }

  public enum IpServicesProperties {
    IP_SERVICES("services"),
    TIMEOUT("timeout-in-milliseconds"),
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
