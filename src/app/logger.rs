use jiff::ZonedDateTime;
use log::{LevelFilter, Log, Metadata, Record};
use std::io::{self, Write};

const VARIABLE: &str = "ELEPHLINK_LOG_LEVEL";

struct Logger;

impl Log for Logger {
    fn enabled(&self, metadata: &Metadata) -> bool {
        metadata.target().starts_with(env!("CARGO_CRATE_NAME"))
    }

    fn log(&self, record: &Record) {
        if self.enabled(record.metadata()) {
            let time = ZonedDateTime::now().strftime("%Y-%m-%d %H:%M:%S").to_string();
            let _ = writeln!(io::stdout(), "{time} {:<5} {}", record.level(), record.args());
        }
    }

    fn flush(&self) {}
}

/// Logs this application's messages, and not those of its libraries, to the standard output.
pub fn install() {
    if log::set_logger(&Logger).is_ok() {
        log::set_max_level(LevelFilter::Info);
    }
}

/// Reads the log level, which keeps its current value when it is not set.
pub fn parse_level(value: Option<String>) -> Result<LevelFilter, String> {
    match value.as_deref().map(str::trim) {
        None | Some("") => Ok(log::max_level()),
        Some(level) => {
            level.parse().map_err(|_| format!("'{VARIABLE}' must be ERROR, WARN, INFO, DEBUG or TRACE, got: {level}"))
        }
    }
}

pub fn level_from_env() -> Result<LevelFilter, String> {
    parse_level(std::env::var(VARIABLE).ok())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_levels_in_any_case() {
        assert_eq!(parse_level(Some("debug ".into())), Ok(LevelFilter::Debug));
        assert_eq!(parse_level(Some("WARN".into())), Ok(LevelFilter::Warn));
        assert_eq!(parse_level(None), Ok(log::max_level()));
    }

    #[test]
    fn refuses_unknown_levels() {
        assert!(parse_level(Some("loud".into())).unwrap_err().contains("ELEPHLINK_LOG_LEVEL"));
    }
}
