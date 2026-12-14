package com.roomelephant.elephlink;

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
import com.roomelephant.elephlink.infra.StartupValidator;
import com.roomelephant.elephlink.infra.TaskManagerImpl;
import com.roomelephant.elephlink.infra.config.EnvironmentConfiguration;
import java.net.http.HttpClient;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger log = LoggerFactory.getLogger(Main.class);

  private static final String CLOUDFLARE_API_URL = "https://api.cloudflare.com/client/v4";

  public static void main(String[] args) {
    log.info("Starting Elephlink ...");

    Core core;
    try {
      HttpClient httpClient = HttpClient.newHttpClient();
      Clock clock = Clock.systemDefaultZone();

      EnvironmentConfiguration configuration = new EnvironmentConfiguration();

      DnsRecordsConfig dnsRecordsConfig = configuration.dnsRecords();
      TaskManager taskManager = new TaskManagerImpl(dnsRecordsConfig, clock);

      CloudflareConfig cloudflareConfig = configuration.cloudflare();
      DnsService dnsService = new CloudFlareService(cloudflareConfig, dnsRecordsConfig.timeout(), httpClient,
          CLOUDFLARE_API_URL);

      IpServiceConfig ipConfig = configuration.ipServices();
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
}
