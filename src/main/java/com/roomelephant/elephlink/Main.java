package com.roomelephant.elephlink;

import com.roomelephant.elephlink.adapters.cloudflare.CloudFlareService;
import com.roomelephant.elephlink.adapters.ipservice.IpServiceImpl;
import com.roomelephant.elephlink.domain.Core;
import com.roomelephant.elephlink.domain.model.ErrorMessages;
import com.roomelephant.elephlink.infra.CronScheduler;
import com.roomelephant.elephlink.infra.StartupValidator;
import com.roomelephant.elephlink.infra.config.EnvironmentConfiguration;
import java.net.http.HttpClient;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger log = LoggerFactory.getLogger(Main.class);

  private static final String CLOUDFLARE_API_URL = "https://api.cloudflare.com/client/v4";

  public static void main() {
    log.info("Starting Elephlink ...");

    Core core;
    CronScheduler scheduler;
    try {
      HttpClient httpClient = HttpClient.newHttpClient();
      Clock clock = Clock.systemDefaultZone();
      EnvironmentConfiguration configuration = new EnvironmentConfiguration();

      scheduler = new CronScheduler(configuration.schedule(), clock);
      core = new Core(
          configuration.dnsRecords(),
          new CloudFlareService(configuration.cloudflare(), httpClient, CLOUDFLARE_API_URL),
          new IpServiceImpl(configuration.ipServices(), httpClient),
          clock);
    } catch (Exception e) {
      log.error("Invalid configuration: {}", ErrorMessages.describe(e));
      log.debug("Failed to load the configuration.", e);
      System.exit(1);
      return;
    }

    if (!new StartupValidator(Thread::sleep).validate(core::verifyRecords)) {
      System.exit(1);
      return;
    }
    scheduler.start(core::sync);
    Runtime.getRuntime().addShutdownHook(new Thread(scheduler::shutdown));
  }
}
