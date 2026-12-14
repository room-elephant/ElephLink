package com.roomelephant.elephlink.infra;

import com.cronutils.model.Cron;
import com.cronutils.model.time.ExecutionTime;
import com.roomelephant.elephlink.common.ErrorMessages;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs a task once straight away and then every time the cron expression matches, on a single background thread.
 */
public class CronScheduler {
  private static final Logger log = LoggerFactory.getLogger(CronScheduler.class);

  private final String expression;
  private final ExecutionTime executionTime;
  private final Clock clock;
  private final ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1);

  public CronScheduler(Cron cron, Clock clock) {
    this.expression = cron.asString();
    this.executionTime = ExecutionTime.forCron(cron);
    this.clock = clock;
    executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
  }

  public void start(Runnable task) {
    log.info("Running now, then on the schedule '{}'.", expression);
    schedule(task, Duration.ZERO);
  }

  /**
   * Cancels the pending run and waits up to one second for a run in progress to finish before interrupting it.
   */
  public void shutdown() {
    log.debug("Shutting down.");
    executor.shutdown();
    try {
      if (!executor.awaitTermination(1, TimeUnit.SECONDS)) {
        executor.shutdownNow();
      }
    } catch (InterruptedException _) {
      executor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  private void schedule(Runnable task, Duration delay) {
    executor.schedule(() -> {
      try {
        task.run();
      } catch (Exception e) {
        log.error("Scheduled run failed: {}", ErrorMessages.describe(e));
        log.debug("Scheduled run failed.", e);
      } finally {
        scheduleNext(task);
      }
    }, delay.toMillis(), TimeUnit.MILLISECONDS);
  }

  private void scheduleNext(Runnable task) {
    Optional<Duration> delay = delayUntilNextRun();
    if (delay.isEmpty()) {
      log.error("Cron expression '{}' has no next execution time. No further updates will run; stopping.",
          expression);
      executor.shutdown();
      return;
    }

    schedule(task, delay.get());
  }

  /**
   * Returns the time left until the cron expression next matches, or empty if it never matches again.
   */
  Optional<Duration> delayUntilNextRun() {
    ZonedDateTime now = ZonedDateTime.now(clock);
    Optional<ZonedDateTime> nextExecution = executionTime.nextExecution(now);
    nextExecution.ifPresent(next -> log.debug("Next execution time: {}.", next));
    return nextExecution.map(next -> Duration.between(now, next));
  }
}
