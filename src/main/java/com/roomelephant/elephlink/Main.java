package com.roomelephant.elephlink;

import com.roomelephant.elephlink.adapters.cloudflare.CloudFlareService;
import com.roomelephant.elephlink.adapters.ipservice.HttpIpService;
import com.roomelephant.elephlink.common.ErrorMessages;
import com.roomelephant.elephlink.domain.DnsSync;
import com.roomelephant.elephlink.infra.CronScheduler;
import com.roomelephant.elephlink.infra.StartupValidator;
import com.roomelephant.elephlink.infra.config.EnvironmentConfiguration;
import com.roomelephant.elephlink.infra.logging.ConsoleLogging;
import java.net.http.HttpClient;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
  private static final Logger log = LoggerFactory.getLogger(Main.class);

  private static final String CLOUDFLARE_API_URL = "https://api.cloudflare.com/client/v4";

  public static void main() {
    ConsoleLogging.configure(System.getProperty("log.level"));
    log.info("Starting Elephlink ...");

    DnsSync dnsSync;
    CronScheduler scheduler;
    try {
      HttpClient httpClient = HttpClient.newHttpClient();
      Clock clock = Clock.systemDefaultZone();
      EnvironmentConfiguration configuration = new EnvironmentConfiguration();

      scheduler = new CronScheduler(configuration.schedule(clock), clock);
      dnsSync = new DnsSync(
          configuration.dnsRecords(),
          new CloudFlareService(configuration.cloudflare(), httpClient, CLOUDFLARE_API_URL),
          new HttpIpService(configuration.ipServices(), httpClient),
          clock);
    } catch (Exception e) {
      log.error("Invalid configuration: {}", ErrorMessages.describe(e));
      log.debug("Failed to load the configuration.", e);
      System.exit(1);
      return;
    }

    if (!new StartupValidator(Thread::sleep).validate(dnsSync::verifyRecords)) {
      System.exit(1);
      return;
    }
    scheduler.start(dnsSync::sync);
    Runtime.getRuntime().addShutdownHook(new Thread(scheduler::shutdown));
  }
}
