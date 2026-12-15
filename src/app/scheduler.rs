use super::cron::Cron;
use super::stop::Stop;
use jiff::ZonedDateTime;
use std::time::Duration;

#[cfg(test)]
mod tests;

/// Runs the task once straight away and then every time the cron expression matches.
///
/// Returns `Ok` only if the expression never matches again.
pub fn run(
    cron: &Cron,
    now: impl Fn() -> ZonedDateTime,
    wait: impl Fn(Duration) -> Result<(), Stop>,
    mut task: impl FnMut(),
) -> Result<(), Stop> {
    log::info!("Running now, then on the schedule '{}'.", cron.expression());
    loop {
        task();
        let current = now();
        let Some(next) = cron.next_after(&current) else {
            log::error!("Cron expression '{}' has no next execution time. Stopping.", cron.expression());
            return Ok(());
        };
        log::debug!("Next execution time: {next}.");
        wait(current.duration_until(&next).unsigned_abs())?;
    }
}
