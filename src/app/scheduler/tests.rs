use super::*;
use std::cell::{Cell, RefCell};

const STOP: Stop = Stop { signal: 15 };

fn noon() -> ZonedDateTime {
    "2026-01-01T12:03:30+00:00[UTC]".parse().unwrap()
}

#[test]
fn runs_straight_away_and_then_on_each_match() {
    let clock = RefCell::new(noon());
    let waits = RefCell::new(Vec::new());
    let runs = Cell::new(0);

    let result = run(
        &Cron::parse("*/5 * * * *").unwrap(),
        || clock.borrow().clone(),
        |delay| {
            waits.borrow_mut().push((runs.get(), delay.as_secs()));
            let later = clock.borrow().checked_add(delay).unwrap();
            clock.replace(later);
            if runs.get() == 3 { Err(STOP) } else { Ok(()) }
        },
        || runs.set(runs.get() + 1),
    );

    assert_eq!(result, Err(STOP));
    assert_eq!(*waits.borrow(), [(1, 90), (2, 300), (3, 300)]);
}

#[test]
fn ends_when_the_expression_never_matches() {
    let runs = Cell::new(0);

    let result = run(&Cron::parse("0 0 30 2 *").unwrap(), noon, |_| panic!("waited"), || runs.set(runs.get() + 1));

    assert_eq!(result, Ok(()));
    assert_eq!(runs.get(), 1);
}
