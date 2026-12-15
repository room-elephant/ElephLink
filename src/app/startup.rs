use super::stop::Stop;
use crate::domain::DnsError;
use std::time::Duration;

#[cfg(test)]
mod tests;

#[derive(Debug, PartialEq)]
pub enum StartupError {
    Refused(String),
    Stopped(Stop),
}

const FIRST_DELAY: Duration = Duration::from_secs(5);
const MAX_DELAY: Duration = Duration::from_secs(300);

/// Runs a check until it passes, waiting from 5 seconds up to 5 minutes between attempts while the DNS provider is
/// unavailable. This covers a host that starts before its network is up. A refusal ends it straight away.
pub fn verify(
    provider: &str,
    check: impl Fn() -> Result<(), DnsError>,
    wait: impl Fn(Duration) -> Result<(), Stop>,
) -> Result<(), StartupError> {
    let mut delay = FIRST_DELAY;
    loop {
        match check() {
            Ok(()) => return Ok(()),
            Err(DnsError::Refused(reason)) => return Err(StartupError::Refused(reason)),
            Err(DnsError::Unavailable(reason)) => {
                let seconds = delay.as_secs();
                log::warn!(
                    "Retrying the configuration check in {seconds} seconds. {provider} is unavailable: {reason}"
                );
            }
        }
        wait(delay).map_err(StartupError::Stopped)?;
        delay = (delay * 2).min(MAX_DELAY);
    }
}
