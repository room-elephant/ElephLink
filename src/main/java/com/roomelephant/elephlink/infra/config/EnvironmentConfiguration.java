package com.roomelephant.elephlink.infra.config;

import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.time.Duration;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Builds the application's configuration from environment variables.
 *
 * <p>Each method throws {@link IllegalArgumentException}, naming the variable, if a setting is missing or invalid.</p>
 */
public class EnvironmentConfiguration {
  static final String CLOUDFLARE_EMAIL = "ELEPHLINK_CLOUDFLARE_EMAIL";
  static final String CLOUDFLARE_KEY = "ELEPHLINK_CLOUDFLARE_KEY";
  static final String CLOUDFLARE_ZONE_ID = "ELEPHLINK_CLOUDFLARE_ZONE_ID";
  static final String DNS_RECORDS = "ELEPHLINK_DNS_RECORDS";
  static final String CRON_EXPRESSION = "ELEPHLINK_CRON_EXPRESSION";
  static final String DNS_TIMEOUT = "ELEPHLINK_DNS_TIMEOUT_SECONDS";
  static final String REFRESH_INTERVAL = "ELEPHLINK_REFRESH_INTERVAL_SECONDS";
  static final String IP_SERVICES = "ELEPHLINK_IP_SERVICES";
  static final String IP_TIMEOUT = "ELEPHLINK_IP_TIMEOUT_SECONDS";

  static final List<String> DEFAULT_IP_SERVICES = List.of(
      "https://api.ipify.org",
      "https://ipv4.icanhazip.com",
      "https://ipinfo.io/ip");
  static final String DEFAULT_CRON_EXPRESSION = "*/5 * * * *";
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration DEFAULT_REFRESH_INTERVAL = Duration.ofHours(1);

  private final EnvironmentReader env;

  public EnvironmentConfiguration() {
    this(System::getenv);
  }

  EnvironmentConfiguration(UnaryOperator<String> env) {
    this.env = new EnvironmentReader(env);
  }

  public CloudflareConfig cloudflare() {
    return new CloudflareConfig(
        env.requiredText(CLOUDFLARE_EMAIL),
        env.requiredText(CLOUDFLARE_KEY),
        env.requiredText(CLOUDFLARE_ZONE_ID));
  }

  public DnsRecordsConfig dnsRecords() {
    return new DnsRecordsConfig(
        env.requiredList(DNS_RECORDS),
        env.text(CRON_EXPRESSION, DEFAULT_CRON_EXPRESSION),
        env.seconds(DNS_TIMEOUT, DEFAULT_TIMEOUT),
        env.seconds(REFRESH_INTERVAL, DEFAULT_REFRESH_INTERVAL));
  }

  public IpServiceConfig ipServices() {
    return new IpServiceConfig(
        env.list(IP_SERVICES, DEFAULT_IP_SERVICES),
        env.seconds(IP_TIMEOUT, DEFAULT_TIMEOUT));
  }
}
