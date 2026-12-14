package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.DNS_RECORDS_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.CRON;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.RECORDS;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.REFRESH_INTERVAL;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.TIMEOUT;

import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import java.time.Duration;
import java.util.Map;

public class RecordsConfigurationLoader extends BaseConfigurationLoader<DnsRecordsConfig> {
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration DEFAULT_REFRESH_INTERVAL = Duration.ofHours(1);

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
