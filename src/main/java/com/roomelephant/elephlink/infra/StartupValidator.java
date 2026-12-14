package com.roomelephant.elephlink.infra;

import com.roomelephant.elephlink.domain.model.ErrorMessages;
import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Validates the configuration at startup, retrying with backoff while Cloudflare can't be reached. This covers a
 * host that starts before its network is up. A configuration error still fails straight away.
 */
public final class StartupValidator {
  private static final Logger log = LoggerFactory.getLogger(StartupValidator.class);

  private static final Duration INITIAL_RETRY_DELAY = Duration.ofSeconds(5);
  private static final Duration MAX_RETRY_DELAY = Duration.ofMinutes(5);

  private final Sleeper sleeper;

  public StartupValidator(Sleeper sleeper) {
    this.sleeper = sleeper;
  }

  /**
   * Runs the validation until it passes, waiting between attempts while it fails with
   * {@link RequestFailedException}.
   *
   * @return {@code true} once the validation passes; {@code false} on any other error or when interrupted.
   */
  public boolean validate(Runnable validation) {
    Duration delay = INITIAL_RETRY_DELAY;
    while (true) {
      try {
        validation.run();
        return true;
      } catch (RequestFailedException e) {
        log.warn("Retrying the configuration check in {} seconds. Could not reach Cloudflare: {}",
            delay.toSeconds(), ErrorMessages.describe(e));
      } catch (Exception e) {
        log.error("Invalid configuration: {}", ErrorMessages.describe(e));
        log.debug("Configuration validation failed.", e);
        return false;
      }

      try {
        sleeper.sleep(delay);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        log.error("Interrupted while waiting to retry the configuration validation.");
        return false;
      }
      delay = delay.multipliedBy(2);
      if (delay.compareTo(MAX_RETRY_DELAY) > 0) {
        delay = MAX_RETRY_DELAY;
      }
    }
  }

  /**
   * Waits between validation attempts.
   */
  @FunctionalInterface
  public interface Sleeper {
    /**
     * Blocks for the given duration.
     *
     * @throws InterruptedException if the thread is interrupted while waiting.
     */
    void sleep(Duration duration) throws InterruptedException;
  }
}
