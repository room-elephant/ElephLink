package com.roomelephant.elephlink.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cronutils.model.Cron;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.parser.CronParser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CronSchedulerTest {
  private CronScheduler scheduler;

  @AfterEach
  void tearDown() {
    if (scheduler != null) {
      scheduler.shutdown();
    }
  }

  @Test
  void delayUntilNextRun() {
    scheduler = scheduler("*/5 * * * *", "2026-01-01T12:03:30Z");

    assertEquals(Optional.of(Duration.ofSeconds(90)), scheduler.delayUntilNextRun());
  }

  @Test
  void failingTaskIsRescheduled() throws InterruptedException {
    scheduler = scheduler("* * * * *", "2026-01-01T12:00:59.900Z");
    CountDownLatch runs = new CountDownLatch(2);

    scheduler.start(() -> {
      runs.countDown();
      throw new IllegalStateException("run failed");
    });

    assertTrue(runs.await(5, TimeUnit.SECONDS));
  }

  @Test
  void stopsWhenCronNeverMatchesAgain() throws InterruptedException {
    scheduler = scheduler("0 0 30 2 *", "2026-01-01T12:00:00Z");
    CountDownLatch firstRun = new CountDownLatch(1);
    CountDownLatch secondRun = new CountDownLatch(2);

    scheduler.start(() -> {
      firstRun.countDown();
      secondRun.countDown();
    });

    assertTrue(firstRun.await(5, TimeUnit.SECONDS));
    assertFalse(secondRun.await(200, TimeUnit.MILLISECONDS), "the task ran again");
  }

  @Test
  void shutdownStopsPendingRuns() throws InterruptedException {
    scheduler = scheduler("* * * * *", "2026-01-01T12:00:59.500Z");
    CountDownLatch firstRun = new CountDownLatch(1);
    CountDownLatch secondRun = new CountDownLatch(2);

    scheduler.start(() -> {
      firstRun.countDown();
      secondRun.countDown();
    });
    assertTrue(firstRun.await(5, TimeUnit.SECONDS));
    Thread.sleep(100);
    assertTimeoutPreemptively(Duration.ofSeconds(3), scheduler::shutdown);

    assertFalse(secondRun.await(1, TimeUnit.SECONDS), "the pending run fired after shutdown");
  }

  @Test
  void shutdownInterruptsSlowRun() throws InterruptedException {
    scheduler = scheduler("* * * * *", "2026-01-01T12:00:00Z");
    CountDownLatch started = new CountDownLatch(1);
    CountDownLatch interrupted = new CountDownLatch(1);

    scheduler.start(() -> {
      started.countDown();
      try {
        new CountDownLatch(1).await();
      } catch (InterruptedException _) {
        interrupted.countDown();
      }
    });
    assertTrue(started.await(5, TimeUnit.SECONDS));
    assertTimeoutPreemptively(Duration.ofSeconds(3), scheduler::shutdown);

    assertTrue(interrupted.await(5, TimeUnit.SECONDS));
  }

  private static CronScheduler scheduler(String cron, String now) {
    Cron parsed = new CronParser(CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX)).parse(cron);
    return new CronScheduler(parsed, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
  }
}
