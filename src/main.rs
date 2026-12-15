mod adapters;
mod app;
mod domain;

use adapters::http_ip::HttpIpSource;
use app::config::Config;
use app::startup::{self, StartupError};
use app::stop::StopListener;
use app::{logger, scheduler};
use domain::DnsSync;
use jiff::ZonedDateTime;
use std::process::ExitCode;
use std::time::Instant;

const VERSION: &str = match option_env!("ELEPHLINK_VERSION") {
    Some(version) => version,
    None => "dev",
};

fn main() -> ExitCode {
    logger::install();
    log::info!("Starting Elephlink {VERSION} ...");
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(StartupError::Stopped(stop)) => {
            log::debug!("Shutting down.");
            std::process::exit(stop.exit_code())
        }
        Err(StartupError::Refused(reason)) => {
            log::error!("Invalid configuration: {reason}");
            ExitCode::FAILURE
        }
    }
}

fn run() -> Result<(), StartupError> {
    let stop = StopListener::install()
        .map_err(|error| StartupError::Refused(format!("Could not listen for stop signals: {error}")))?;
    log::set_max_level(logger::level_from_env().map_err(StartupError::Refused)?);
    let config =
        Config::load(&|name| std::env::var(name).ok(), &ZonedDateTime::now()).map_err(StartupError::Refused)?;

    let dns = adapters::dns_provider(config.provider, &config.http);
    let ips = HttpIpSource::new(config.ip_services, config.ip_timeout, &config.http);
    let mut sync = DnsSync::new(config.records, config.refresh_interval, dns, Box::new(ips));

    startup::verify(sync.provider_name(), || sync.verify_records(), |delay| stop.wait(delay))?;
    scheduler::run(&config.cron, ZonedDateTime::now, |delay| stop.wait(delay), || sync.sync(Instant::now()))
        .map_err(StartupError::Stopped)
}
