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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TaskManagerImplTest {
  private TaskManagerImpl taskManager;

  @AfterEach
  void tearDown() {
    if (taskManager != null) {
      taskManager.shutdown();
    }
  }

  @Test
  void delayUntilNextRun() {
    taskManager = manager("*/5 * * * *", "2026-01-01T12:03:30Z");

    assertEquals(Optional.of(Duration.ofSeconds(90)), taskManager.delayUntilNextRun());
  }

  @Test
  void failingTaskIsRescheduled() throws InterruptedException {
    taskManager = manager("* * * * *", "2026-01-01T12:00:59.900Z");
    CountDownLatch runs = new CountDownLatch(2);

    taskManager.execute(() -> {
      runs.countDown();
      throw new IllegalStateException("run failed");
    }, 0);

    assertTrue(runs.await(5, TimeUnit.SECONDS));
  }

  @Test
  void stopsWhenCronNeverMatchesAgain() throws InterruptedException {
    taskManager = manager("0 0 30 2 *", "2026-01-01T12:00:00Z");
    AtomicInteger runs = new AtomicInteger();
    CountDownLatch ran = new CountDownLatch(1);

    taskManager.execute(() -> {
      runs.incrementAndGet();
      ran.countDown();
    }, 0);

    assertTrue(ran.await(5, TimeUnit.SECONDS));
    Thread.sleep(200);
    assertEquals(1, runs.get());
  }

  @Test
  void shutdownStopsPendingRuns() throws InterruptedException {
    taskManager = manager("* * * * *", "2026-01-01T12:00:00Z");
    AtomicBoolean ran = new AtomicBoolean();

    taskManager.execute(() -> ran.set(true), 1_500);
    assertTimeoutPreemptively(Duration.ofSeconds(3), taskManager::shutdown);

    Thread.sleep(2_000);
    assertFalse(ran.get(), "the pending run fired after shutdown");
  }

  private static TaskManagerImpl manager(String cron, String now) {
    Cron parsed = new CronParser(CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX)).parse(cron);
    return new TaskManagerImpl(parsed, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
  }
}
