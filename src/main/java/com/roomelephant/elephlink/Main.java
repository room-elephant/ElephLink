package com.roomelephant.elephlink;

import static com.roomelephant.elephlink.infra.config.ConfigurationProperties.CLOUDFLARE_CONFIGURATION_FILE;
import static com.roomelephant.elephlink.infra.config.ConfigurationProperties.IP_LIST_CONFIGURATION_FILE;
import static com.roomelephant.elephlink.infra.config.ConfigurationProperties.RECORDS_CONFIGURATION_FILE;

import com.roomelephant.elephlink.adapters.cloudflare.CloudFlareService;
import com.roomelephant.elephlink.adapters.cloudflare.config.CloudflareConfig;
import com.roomelephant.elephlink.adapters.ipservice.IpServiceImpl;
import com.roomelephant.elephlink.domain.Core;
import com.roomelephant.elephlink.domain.DnsService;
import com.roomelephant.elephlink.domain.IpService;
import com.roomelephant.elephlink.domain.TaskManager;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.ErrorMessages;
import com.roomelephant.elephlink.domain.model.IpServiceConfig;
import com.roomelephant.elephlink.domain.model.RequestFailedException;
import com.roomelephant.elephlink.infra.ConfigLoader;
import com.roomelephant.elephlink.infra.TaskManagerImpl;
import com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader;
import com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader;
import com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger log = LoggerFactory.getLogger(Main.class);

  private static final String CLOUDFLARE_API_URL = "https://api.cloudflare.com/client/v4";

  private static final Duration INITIAL_RETRY_DELAY = Duration.ofSeconds(5);
  private static final Duration MAX_RETRY_DELAY = Duration.ofMinutes(5);

  public static void main(String[] args) {
    log.info("Starting Elephlink ...");
    Map<String, String> parameters = parser.apply(args);

    Core core;
    try {
      HttpClient httpClient = HttpClient.newHttpClient();
      Clock clock = Clock.systemDefaultZone();

      ConfigLoader<DnsRecordsConfig> dnsRecordsLoader = new RecordsConfigurationLoader();
      DnsRecordsConfig dnsRecordsConfig = dnsRecordsLoader.load(parameters.get(RECORDS_CONFIGURATION_FILE.key()));
      TaskManager taskManager = new TaskManagerImpl(dnsRecordsConfig, clock);

      ConfigLoader<CloudflareConfig> cloudflareLoader = new CloudflareConfigurationLoader();
      CloudflareConfig cloudflareConfig = cloudflareLoader.load(parameters.get(CLOUDFLARE_CONFIGURATION_FILE.key()));
      DnsService dnsService = new CloudFlareService(cloudflareConfig, dnsRecordsConfig.timeout(), httpClient,
          CLOUDFLARE_API_URL);

      ConfigLoader<IpServiceConfig> ipServicesLoader = new IpServiceConfigurationLoader();
      IpServiceConfig ipConfig = ipServicesLoader.load(parameters.get(IP_LIST_CONFIGURATION_FILE.key()));
      IpService ipServiceImpl = new IpServiceImpl(ipConfig, httpClient);

      core = new Core(dnsRecordsConfig, dnsService, ipServiceImpl, taskManager, clock);
    } catch (Exception e) {
      log.error("Invalid configuration: {}", ErrorMessages.describe(e));
      log.debug("Failed to load the configuration.", e);
      System.exit(1);
      return;
    }

    if (!validateWithRetry(core)) {
      System.exit(1);
      return;
    }
    core.start();
  }

  /**
   * Validates the configuration, retrying with backoff while Cloudflare can't be reached. This covers a host
   * that starts before its network is up. A configuration error still fails straight away.
   */
  private static boolean validateWithRetry(Core core) {
    Duration delay = INITIAL_RETRY_DELAY;
    while (true) {
      try {
        core.validateConfigurations();
        return true;
      } catch (RequestFailedException e) {
        log.warn("Retrying the configuration check in {} seconds. Could not reach Cloudflare: {}",
            delay.toSeconds(), ErrorMessages.describe(e));
      } catch (Exception e) {
        log.error("Invalid configuration: {}", ErrorMessages.describe(e));
        log.debug("Configuration validation failed.", e);
        return false;
      }

      try {
        Thread.sleep(delay);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        log.error("Interrupted while waiting to retry the configuration validation.");
        return false;
      }
      delay = delay.multipliedBy(2);
      if (delay.compareTo(MAX_RETRY_DELAY) > 0) {
        delay = MAX_RETRY_DELAY;
      }
    }
  }

  private static final Function<String[], Map<String, String>> parser = parameters -> Arrays.stream(parameters)
      .filter(arg -> arg.startsWith("--") && arg.contains("="))
      .map(arg -> arg.substring(2).split("=", 2))
      .filter(parts -> parts.length == 2)
      .collect(Collectors.toMap(
          parts -> parts[0],
          parts -> parts[1],
          (existing, replacement) -> replacement
      ));
}