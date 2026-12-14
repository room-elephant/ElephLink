package com.roomelephant.elephlink.infra.config;

import com.cronutils.model.Cron;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;
import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.common.ErrorMessages;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Builds the application's configuration from environment variables.
 *
 * <p>Each method throws {@link IllegalArgumentException}, naming the variable, if a setting is missing or invalid.</p>
 */
public class EnvironmentConfiguration {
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
  private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);
  private static final Duration DEFAULT_REFRESH_INTERVAL = Duration.ofHours(1);
  private static final CronParser CRON_PARSER =
      new CronParser(CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX));

  private final EnvironmentReader env;

  public EnvironmentConfiguration() {
    this(System::getenv);
  }

  EnvironmentConfiguration(UnaryOperator<String> env) {
    this.env = new EnvironmentReader(env);
  }

  public CloudflareConfig cloudflare() {
    return new CloudflareConfig(
        env.requiredText(CLOUDFLARE_KEY),
        env.requiredText(CLOUDFLARE_ZONE_ID),
        env.seconds(DNS_TIMEOUT, DEFAULT_TIMEOUT));
  }

  public DnsRecordsConfig dnsRecords() {
    return new DnsRecordsConfig(
        env.requiredList(DNS_RECORDS),
        env.seconds(REFRESH_INTERVAL, DEFAULT_REFRESH_INTERVAL));
  }

  /**
   * Reads the update schedule, which must be a UNIX cron expression that matches at least one date after the
   * clock's current time.
   */
  public Cron schedule(Clock clock) {
    String expression = env.text(CRON_EXPRESSION, DEFAULT_CRON_EXPRESSION);
    Cron cron;
    try {
      cron = CRON_PARSER.parse(expression);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("'" + CRON_EXPRESSION + "' is not a valid UNIX cron expression, got '"
          + expression + "': " + ErrorMessages.describe(e), e);
    }
    if (ExecutionTime.forCron(cron).nextExecution(ZonedDateTime.now(clock)).isEmpty()) {
      throw new IllegalArgumentException("'" + CRON_EXPRESSION + "' never matches a date, so the records would "
          + "never be updated, got '" + expression + "'.");
    }
    return cron;
  }

  /**
   * Reads the IP services, which must be http or https URLs with a host.
   */
  public IpServiceConfig ipServices() {
    return new IpServiceConfig(
        env.list(IP_SERVICES, DEFAULT_IP_SERVICES).stream().map(EnvironmentConfiguration::ipServiceUri).toList(),
        env.seconds(IP_TIMEOUT, DEFAULT_TIMEOUT));
  }

  private static URI ipServiceUri(String value) {
    URI uri;
    try {
      uri = new URI(value);
    } catch (URISyntaxException e) {
      throw new IllegalArgumentException(invalidIpService(value, ErrorMessages.describe(e)), e);
    }
    String scheme = uri.getScheme();
    boolean web = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    if (!web || uri.getHost() == null) {
      throw new IllegalArgumentException(invalidIpService(value, "use an http or https URL with a host"));
    }
    return uri;
  }

  private static String invalidIpService(String value, String reason) {
    return "'" + IP_SERVICES + "' has an invalid URL '" + value + "': " + reason + ".";
  }
}
