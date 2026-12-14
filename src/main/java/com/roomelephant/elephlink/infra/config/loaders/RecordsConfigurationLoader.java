package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.DNS_RECORDS_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.CRON;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.RECORDS;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.REFRESH_INTERVAL;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.TIMEOUT;

import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public class RecordsConfigurationLoader extends BaseConfigurationLoader<DnsRecordsConfig> {
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration DEFAULT_REFRESH_INTERVAL = Duration.ofHours(1);
  private static final List<EnvVariable> ENV_VARIABLES = List.of(
      EnvVariable.list("ELEPHLINK_DNS_RECORDS", RECORDS.key()),
      EnvVariable.text("ELEPHLINK_CRON_EXPRESSION", CRON.key()),
      EnvVariable.seconds("ELEPHLINK_DNS_TIMEOUT_SECONDS", TIMEOUT.key()),
      EnvVariable.seconds("ELEPHLINK_REFRESH_INTERVAL_SECONDS", REFRESH_INTERVAL.key()));

  public RecordsConfigurationLoader() {
    this(System::getenv);
  }

  RecordsConfigurationLoader(UnaryOperator<String> env) {
    super(env);
  }

  @Override
  protected DnsRecordsConfig convert(Map<String, Object> ymlConfig) {
    return new DnsRecordsConfig(
        getRequiredStringList(ymlConfig, RECORDS.key()),
        getRequiredString(ymlConfig, CRON.key()),
        getDuration(ymlConfig, TIMEOUT.key(), DEFAULT_TIMEOUT),
        getDuration(ymlConfig, REFRESH_INTERVAL.key(), DEFAULT_REFRESH_INTERVAL));

  }

  @Override
  protected String getFileName() {
    return DNS_RECORDS_FILE.key();
  }

  @Override
  protected List<EnvVariable> getEnvVariables() {
    return ENV_VARIABLES;
  }

  public enum RecordProperties {
    RECORDS("records"),
    CRON("cron-expression"),
    TIMEOUT("timeout-in-seconds"),
    REFRESH_INTERVAL("refresh-interval-in-seconds");

    private final String key;

    RecordProperties(String key) {
      this.key = key;
    }

    public String key() {
      return key;
    }
  }
}
