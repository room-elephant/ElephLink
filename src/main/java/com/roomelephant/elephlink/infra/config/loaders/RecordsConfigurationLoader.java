package com.roomelephant.elephlink.infra.config.loaders;

import static com.roomelephant.elephlink.infra.config.ConfigurationFiles.DNS_RECORDS_FILE;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.CRON;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.RECORDS;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.REFRESH_INTERVAL;
import static com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader.RecordProperties.TIMEOUT;

import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import java.time.Duration;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class RecordsConfigurationLoader extends BaseConfigurationLoader<DnsRecordsConfig> {
  private static final long DEFAULT_REFRESH_INTERVAL_MINUTES = 60;

  @Override
  protected DnsRecordsConfig convert(Map<String, Object> ymlConfig) {
    return DnsRecordsConfig.builder()
        .records(getRequiredStringList(ymlConfig, RECORDS.key()))
        .cronExpression(getRequiredString(ymlConfig, CRON.key()))
        .timeout(getDuration(ymlConfig, TIMEOUT.key()))
        .refreshInterval(getRefreshInterval(ymlConfig))
        .build();

  }

  private Duration getRefreshInterval(Map<String, Object> ymlConfig) {
    Object raw = ymlConfig.get(REFRESH_INTERVAL.key());
    if (raw == null) {
      log.info("{} not set. Using default of {} minutes.", REFRESH_INTERVAL.key(), DEFAULT_REFRESH_INTERVAL_MINUTES);
      return Duration.ofMinutes(DEFAULT_REFRESH_INTERVAL_MINUTES);
    }
    if (!(raw instanceof Number minutes) || minutes.longValue() <= 0) {
      throw new IllegalArgumentException(
          "'" + REFRESH_INTERVAL.key() + "' must be a positive number of minutes, got: " + raw);
    }
    return Duration.ofMinutes(minutes.longValue());
  }

  @Override
  protected String getFileName() {
    return DNS_RECORDS_FILE.key();
  }

  public enum RecordProperties {
    RECORDS("records"),
    CRON("cron-expression"),
    TIMEOUT("timeout-in-milliseconds"),
    REFRESH_INTERVAL("refresh-interval-in-minutes");

    private final String key;

    RecordProperties(String key) {
      this.key = key;
    }

    public String key() {
      return key;
    }
  }
}
