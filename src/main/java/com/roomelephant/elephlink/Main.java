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
import com.roomelephant.elephlink.infra.ConfigLoader;
import com.roomelephant.elephlink.infra.StartupValidator;
import com.roomelephant.elephlink.infra.TaskManagerImpl;
import com.roomelephant.elephlink.infra.config.loaders.CloudflareConfigurationLoader;
import com.roomelephant.elephlink.infra.config.loaders.IpServiceConfigurationLoader;
import com.roomelephant.elephlink.infra.config.loaders.RecordsConfigurationLoader;
import java.net.http.HttpClient;
import java.time.Clock;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger log = LoggerFactory.getLogger(Main.class);

  private static final String CLOUDFLARE_API_URL = "https://api.cloudflare.com/client/v4";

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

    if (!new StartupValidator(Thread::sleep).validate(core::validateConfigurations)) {
      System.exit(1);
      return;
    }
    core.start();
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