package com.roomelephant.elephlink.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class StartupValidatorTest {
  private final List<Duration> delays = new ArrayList<>();
  private final StartupValidator validator = new StartupValidator(delays::add);

  @Test
  void passesFirstTime() {
    assertTrue(validator.validate(() -> { }));
    assertEquals(List.of(), delays);
  }

  @Test
  void backsOffUntilReachable() {
    AtomicInteger attempts = new AtomicInteger();

    boolean valid = validator.validate(() -> {
      if (attempts.incrementAndGet() <= 8) {
        throw new RequestFailedException("Cloudflare unreachable");
      }
    });

    assertTrue(valid);
    assertEquals(List.of(Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(20), Duration.ofSeconds(40),
        Duration.ofSeconds(80), Duration.ofSeconds(160), Duration.ofMinutes(5), Duration.ofMinutes(5)), delays);
  }

  @Test
  void configErrorStopsImmediately() {
    assertFalse(validator.validate(() -> {
      throw new IllegalArgumentException("bad token");
    }));
    assertEquals(List.of(), delays);
  }

  @Test
  void interruptedWhileWaiting() {
    StartupValidator interrupted = new StartupValidator(delay -> {
      throw new InterruptedException();
    });

    assertFalse(interrupted.validate(() -> {
      throw new RequestFailedException("Cloudflare unreachable");
    }));
    assertTrue(Thread.interrupted());
  }
}
