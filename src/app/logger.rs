use jiff::ZonedDateTime;
use log::{LevelFilter, Log, Metadata, Record};
use std::io::{self, Write};

const VARIABLE: &str = "ELEPHLINK_LOG_LEVEL";

struct Logger;

impl Log for Logger {
    fn enabled(&self, metadata: &Metadata) -> bool {
        metadata.target().split("::").next() == Some(env!("CARGO_CRATE_NAME"))
    }

    fn log(&self, record: &Record) {
        if let Some(line) = line(&ZonedDateTime::now(), record) {
            let _ = writeln!(io::stdout(), "{line}");
        }
    }

    fn flush(&self) {}
}

fn line(time: &ZonedDateTime, record: &Record) -> Option<String> {
    Logger
        .enabled(record.metadata())
        .then(|| format!("{} {:<5} {}", time.strftime("%Y-%m-%d %H:%M:%S"), record.level(), record.args()))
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
    }

    fn line_from(target: &str) -> Option<String> {
        let time = "2026-01-01T12:03:30+00:00[UTC]".parse().unwrap();
        let mut record = Record::builder();
        line(&time, &record.level(log::Level::Warn).target(target).args(format_args!("hello")).build())
    }

    #[test]
    fn writes_the_time_level_and_message() {
        assert_eq!(line_from("elephlink::app"), Some("2026-01-01 12:03:30 WARN  hello".into()));
    }

    #[test]
    fn leaves_out_the_messages_of_libraries() {
        assert_eq!(line_from("ureq::run"), None);
        assert_eq!(line_from("elephlink_other"), None);
    }

    #[test]
    fn starts_at_info_and_stays_there_when_no_level_is_set() {
        install();

        let level = parse_level(None);

        log::set_max_level(LevelFilter::Off);
        assert_eq!(level, Ok(LevelFilter::Info));
        assert_eq!(parse_level(Some(" ".into())), Ok(LevelFilter::Off));
    }

    #[test]
    fn refuses_unknown_levels() {
        assert!(parse_level(Some("loud".into())).unwrap_err().contains("ELEPHLINK_LOG_LEVEL"));
    }
}
