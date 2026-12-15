use super::*;
use jiff::Timestamp;
use jiff::tz::TimeZone;

fn lisbon(time: &str) -> ZonedDateTime {
    time.parse::<Timestamp>().unwrap().to_zoned_datetime(TimeZone::get("Europe/Lisbon").unwrap())
}

fn next_runs(expression: &str, from: &str, count: usize) -> Vec<String> {
    let cron = Cron::parse(expression).unwrap();
    let mut now = lisbon(from);
    let mut runs = Vec::new();
    while runs.len() < count {
        now = cron.next_after(&now).unwrap();
        runs.push(now.strftime("%Y-%m-%d %H:%M%:z").to_string());
    }
    runs
}

#[track_caller]
fn assert_runs(expression: &str, expected: [&str; 4]) {
    assert_eq!(
        next_runs(expression, "2026-01-01T12:03:30Z", 4),
        expected.map(|run| format!("{run}+00:00")),
        "{expression}"
    );
}

#[test]
fn steps() {
    assert_runs("*/5 * * * *", ["2026-01-01 12:05", "2026-01-01 12:10", "2026-01-01 12:15", "2026-01-01 12:20"]);
    assert_runs("5/20 * * * *", ["2026-01-01 12:05", "2026-01-01 12:25", "2026-01-01 12:45", "2026-01-01 13:05"]);
    assert_runs("5-50/20 2 * * *", ["2026-01-02 02:05", "2026-01-02 02:25", "2026-01-02 02:45", "2026-01-03 02:05"]);
}

#[test]
fn days_of_week_and_names() {
    let sundays = ["2026-01-04 03:00", "2026-01-11 03:00", "2026-01-18 03:00", "2026-01-25 03:00"];
    assert_runs("0 3 * * 7", sundays);
    assert_runs("0 3 * * 0", sundays);
    assert_runs("0 3 * JAN SUN", sundays);
    assert_runs("0  3 * * 0", sundays);
    assert_runs("0 3 * jan mon-fri", ["2026-01-02 03:00", "2026-01-05 03:00", "2026-01-06 03:00", "2026-01-07 03:00"]);
    assert_runs("0 3 * * 5-7", ["2026-01-02 03:00", "2026-01-03 03:00", "2026-01-04 03:00", "2026-01-09 03:00"]);
}

#[test]
fn either_day_field_matches_when_both_are_restricted() {
    assert_runs("0 3 13 * 5", ["2026-01-02 03:00", "2026-01-09 03:00", "2026-01-13 03:00", "2026-01-16 03:00"]);
    assert_runs("0 3 */2 * 1", ["2026-01-03 03:00", "2026-01-05 03:00", "2026-01-07 03:00", "2026-01-09 03:00"]);
}

#[test]
fn rare_dates() {
    assert_runs("0,30 1 29 2 *", ["2028-02-29 01:00", "2028-02-29 01:30", "2032-02-29 01:00", "2032-02-29 01:30"]);
    assert_eq!(next_runs("0 0 29 2 *", "2096-03-01T12:00:00Z", 1), ["2104-02-29 00:00+00:00"]);
    assert_eq!(
        next_runs("0 0 31 * *", "2026-01-01T12:03:30Z", 3),
        ["2026-01-31 00:00+00:00", "2026-03-31 00:00+01:00", "2026-05-31 00:00+01:00"]
    );
}

#[test]
fn a_date_that_does_not_exist_never_matches() {
    assert!(Cron::parse("0 0 30 2 *").unwrap().next_after(&lisbon("2026-01-01T12:00:00Z")).is_none());
}

#[test]
fn a_matching_minute_is_not_its_own_next_run() {
    assert_eq!(next_runs("* * * * *", "2026-01-01T12:03:00Z", 1), ["2026-01-01 12:04+00:00"]);
}

#[test]
fn a_time_skipped_by_the_clock_change_waits_for_the_next_day() {
    assert_eq!(next_runs("30 1 * * *", "2026-03-28T12:00:00Z", 1), ["2026-03-30 01:30+01:00"]);
}

#[test]
fn runs_continue_through_the_repeated_hour() {
    assert_eq!(
        next_runs("*/30 * * * *", "2026-10-25T00:00:00Z", 4),
        ["2026-10-25 01:30+01:00", "2026-10-25 01:00+00:00", "2026-10-25 01:30+00:00", "2026-10-25 02:00+00:00"]
    );
}

#[test]
fn rejects_invalid_expressions() {
    for expression in [
        "",
        "every day",
        "* * * *",
        "* * * * * *",
        "@daily",
        "60 * * * *",
        "* 24 * * *",
        "* * 0 * *",
        "* * 32 * *",
        "* * * 13 *",
        "* * * * 8",
        "0 3 * * 6-1",
        "0 22-2 * * *",
        "*/0 * * * *",
        "*/90 * * * *",
        "1,2, 3 * * * *",
        ", * * * *",
        "+5 * * * *",
        "0 0 L * *",
        "0 0 1W * *",
        "0 0 * * 1#2",
        "0 0 * * 5L",
        "0 0 ? * 1",
        "- * * * *",
        "JAN * * * *",
    ] {
        assert!(Cron::parse(expression).is_err(), "'{expression}' was accepted");
    }
}

#[test]
fn says_which_field_is_wrong() {
    assert_eq!(Cron::parse("* 24 * * *").unwrap_err(), "'24' is not a valid hour");
    assert_eq!(Cron::parse("* * *").unwrap_err(), "it has 3 fields instead of 5");
}
