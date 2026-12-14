package com.roomelephant.elephlink.infra;

import com.cronutils.model.Cron;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;
import com.roomelephant.elephlink.domain.TaskManager;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.ErrorMessages;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TaskManagerImpl implements TaskManager {
  private static final Logger log = LoggerFactory.getLogger(TaskManagerImpl.class);

  private final DnsRecordsConfig dnsRecordsConfig;
  private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
  private final CronParser parser = new CronParser(CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX));
  private Cron cron;

  public TaskManagerImpl(DnsRecordsConfig dnsRecordsConfig) {
    this.dnsRecordsConfig = dnsRecordsConfig;
  }

  @Override
  public void validateCronExpression() {
    String expression = dnsRecordsConfig.cronExpression();
    Cron parsed;
    try {
      parsed = parser.parse(expression);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("Cron expression '" + expression
          + "' is not valid: " + ErrorMessages.describe(e) + ". Please use a UNIX cron expression.", e);
    }
    if (ExecutionTime.forCron(parsed).nextExecution(ZonedDateTime.now()).isEmpty()) {
      throw new IllegalArgumentException("Cron expression '" + expression
          + "' never matches a date, so the records would never be updated. Please use a different one.");
    }
    cron = parsed;
  }

  @Override
  public void execute(Runnable task, long delay) {
    executor.schedule(() -> {
      try {
        task.run();
      } catch (Exception e) {
        log.error("Scheduled run failed: {}", ErrorMessages.describe(e));
        log.debug("Scheduled run failed.", e);
      } finally {
        scheduleNext(task);
      }
    }, delay, TimeUnit.MILLISECONDS);
  }

  private void scheduleNext(Runnable task) {
    ExecutionTime executionTime = ExecutionTime.forCron(cron);
    ZonedDateTime now = ZonedDateTime.now();
    Optional<ZonedDateTime> nextExecution = executionTime.nextExecution(now);

    if (nextExecution.isEmpty()) {
      log.error("Cron expression '{}' has no next execution time. No further updates will run; stopping.",
          dnsRecordsConfig.cronExpression());
      executor.shutdown();
      return;
    }

    Duration between = Duration.between(now, nextExecution.get());
    log.info("Next execution time: {}.", nextExecution.get());
    execute(task, between.toMillis());
  }

  @Override
  public void shutdown() {
    log.debug("Shutting down.");
    executor.shutdown();
    try {
      if (!executor.awaitTermination(1, TimeUnit.SECONDS)) {
        executor.shutdownNow();
      }
    } catch (InterruptedException e) {
      executor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
