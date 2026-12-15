use jiff::{Timestamp, ToSpan, ZonedDateTime};

#[cfg(test)]
mod tests;

/// A UNIX cron expression: minute, hour, day of month, month and day of week.
///
/// When both the day of month and the day of week are restricted, a day that matches either one counts.
#[derive(Debug)]
pub struct Cron {
    expression: String,
    minutes: u64,
    hours: u64,
    days_of_month: Option<u64>,
    months: u64,
    days_of_week: Option<u64>,
}

struct Field {
    name: &'static str,
    min: u32,
    max: u32,
    names: &'static [&'static str],
}

const MINUTE: Field = Field { name: "minute", min: 0, max: 59, names: &[] };
const HOUR: Field = Field { name: "hour", min: 0, max: 23, names: &[] };
const DAY_OF_MONTH: Field = Field { name: "day of month", min: 1, max: 31, names: &[] };
const MONTH: Field = Field {
    name: "month",
    min: 1,
    max: 12,
    names: &["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"],
};
const DAY_OF_WEEK: Field =
    Field { name: "day of week", min: 0, max: 7, names: &["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"] };

const SUNDAY: u64 = 1;
const SUNDAY_AS_SEVEN: u64 = 1 << 7;
const LONGEST_GAP_YEARS: i64 = 9;

impl Cron {
    pub fn parse(expression: &str) -> Result<Self, String> {
        let fields: Vec<&str> = expression.split_whitespace().collect();
        let [minute, hour, day_of_month, month, day_of_week] = fields[..] else {
            return Err(format!("it has {} fields instead of 5", fields.len()));
        };
        Ok(Self {
            expression: expression.into(),
            minutes: MINUTE.parse(minute)?,
            hours: HOUR.parse(hour)?,
            days_of_month: DAY_OF_MONTH.parse_restriction(day_of_month)?,
            months: MONTH.parse(month)?,
            days_of_week: DAY_OF_WEEK
                .parse_restriction(day_of_week)?
                .map(|days| if days & SUNDAY_AS_SEVEN == 0 { days } else { days | SUNDAY }),
        })
    }

    pub fn expression(&self) -> &str {
        &self.expression
    }

    /// The first matching minute after the given time, or `None` if the expression never matches.
    pub fn next_after(&self, now: &ZonedDateTime) -> Option<ZonedDateTime> {
        let next_minute = (now.timestamp().as_second().div_euclid(60) + 1) * 60;
        let mut time = Timestamp::from_second(next_minute).ok()?.to_zoned_datetime(now.time_zone().clone());
        let end = now.checked_add(LONGEST_GAP_YEARS.years()).ok()?;
        while time < end {
            if !self.matches_day(&time) {
                time = time.tomorrow().ok()?.start_of_day().ok()?;
            } else if !contains(self.hours, time.hour()) {
                time = time.checked_add((60 - i64::from(time.minute())).minutes()).ok()?;
            } else if !contains(self.minutes, time.minute()) {
                time = time.checked_add(1.minute()).ok()?;
            } else {
                return Some(time);
            }
        }
        None
    }

    fn matches_day(&self, time: &ZonedDateTime) -> bool {
        let in_month = |days| contains(days, time.day());
        let in_week = |days| contains(days, time.weekday().to_sunday_zero_offset());
        contains(self.months, time.month())
            && match (self.days_of_month, self.days_of_week) {
                (None, None) => true,
                (Some(days), None) => in_month(days),
                (None, Some(days)) => in_week(days),
                (Some(month_days), Some(week_days)) => in_month(month_days) || in_week(week_days),
            }
    }
}

impl Field {
    fn parse_restriction(&self, text: &str) -> Result<Option<u64>, String> {
        if text == "*" { Ok(None) } else { self.parse(text).map(Some) }
    }

    fn parse(&self, text: &str) -> Result<u64, String> {
        text.split(',').try_fold(0, |values, part| Ok(values | self.parse_part(part)?))
    }

    fn parse_part(&self, part: &str) -> Result<u64, String> {
        let invalid = || format!("'{part}' is not a valid {}", self.name);
        let (range, step) = match part.split_once('/') {
            Some((range, step)) => {
                (range, Some(number(step).filter(|step| (1..=self.max).contains(step)).ok_or_else(invalid)?))
            }
            None => (part, None),
        };
        let (first, last) = match range.split_once('-') {
            Some((first, last)) => (self.value(first), self.value(last)),
            None if range == "*" => (Some(self.min), Some(self.max)),
            None if step.is_some() => (self.value(range), Some(self.max)),
            None => (self.value(range), self.value(range)),
        };
        match (first, last) {
            (Some(first), Some(last)) if first <= last => {
                Ok((first..=last).step_by(step.unwrap_or(1) as usize).fold(0, |values, value| values | 1 << value))
            }
            _ => Err(invalid()),
        }
    }

    fn value(&self, text: &str) -> Option<u32> {
        let named = self.names.iter().zip(self.min..).find(|(name, _)| name.eq_ignore_ascii_case(text));
        named.map(|(_, value)| value).or_else(|| number(text)).filter(|value| (self.min..=self.max).contains(value))
    }
}

fn number(text: &str) -> Option<u32> {
    text.bytes().all(|byte| byte.is_ascii_digit()).then(|| text.parse().ok()).flatten()
}

fn contains(values: u64, value: i8) -> bool {
    values & (1 << value) != 0
}
