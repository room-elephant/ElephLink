package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.IP_SERVICES_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader.IpServicesProperties.IP_SERVICES;
import static com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader.IpServicesProperties.TIMEOUT;

import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public class IpServiceConfigurationLoader extends BaseConfigurationLoader<IpServiceConfig> {
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1);
  private static final List<EnvVariable> ENV_VARIABLES = List.of(
      EnvVariable.list("ELEPHLINK_IP_SERVICES", IP_SERVICES.key()),
      EnvVariable.seconds("ELEPHLINK_IP_TIMEOUT_SECONDS", TIMEOUT.key()));

  public IpServiceConfigurationLoader() {
    this(System::getenv);
  }

  IpServiceConfigurationLoader(UnaryOperator<String> env) {
    super(env);
  }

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

  @Override
  protected List<EnvVariable> getEnvVariables() {
    return ENV_VARIABLES;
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
