package com.roomelephant.elephlink.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
  void rejectsUnparsableCron() {
    taskManager = manager("not a cron", "2026-01-01T12:00:00Z");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, taskManager::validateCronExpression);

    assertTrue(e.getMessage().contains("Cron expression 'not a cron' is not valid"), e.getMessage());
    assertTrue(e.getMessage().contains("UNIX cron expression"), e.getMessage());
  }

  @Test
  void rejectsCronThatNeverRuns() {
    taskManager = manager("0 0 30 2 *", "2026-01-01T12:00:00Z");

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, taskManager::validateCronExpression);

    assertTrue(e.getMessage().contains("never matches a date"), e.getMessage());
  }

  @Test
  void delayUntilNextRun() {
    taskManager = manager("*/5 * * * *", "2026-01-01T12:03:30Z");
    taskManager.validateCronExpression();

    assertEquals(Optional.of(Duration.ofSeconds(90)), taskManager.delayUntilNextRun());
  }

  @Test
  void failingTaskIsRescheduled() throws InterruptedException {
    taskManager = manager("* * * * *", "2026-01-01T12:00:59.900Z");
    taskManager.validateCronExpression();
    CountDownLatch runs = new CountDownLatch(2);

    taskManager.execute(() -> {
      runs.countDown();
      throw new IllegalStateException("run failed");
    }, 0);

    assertTrue(runs.await(5, TimeUnit.SECONDS));
  }

  @Test
  void shutdownStopsPendingRuns() throws InterruptedException {
    taskManager = manager("* * * * *", "2026-01-01T12:00:00Z");
    taskManager.validateCronExpression();
    AtomicBoolean ran = new AtomicBoolean();

    taskManager.execute(() -> ran.set(true), 1_500);
    assertTimeoutPreemptively(Duration.ofSeconds(3), taskManager::shutdown);

    Thread.sleep(2_000);
    assertFalse(ran.get(), "the pending run fired after shutdown");
  }

  private static TaskManagerImpl manager(String cron, String now) {
    DnsRecordsConfig config = new DnsRecordsConfig(List.of("a.example.com"), cron, Duration.ofSeconds(1),
        Duration.ofHours(1));
    return new TaskManagerImpl(config, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
  }
}
