use super::*;
use std::cell::{Cell, RefCell};

fn unavailable() -> Result<(), DnsError> {
    Err(DnsError::Unavailable("down".into()))
}

#[test]
fn passes_the_first_time_without_waiting() {
    assert_eq!(verify("Fake", || Ok(()), |_| panic!("waited")), Ok(()));
}

#[test]
fn backs_off_until_the_provider_answers() {
    let attempts = Cell::new(0);
    let waits = RefCell::new(Vec::new());

    let result = verify(
        "Fake",
        || {
            attempts.set(attempts.get() + 1);
            if attempts.get() > 8 { Ok(()) } else { unavailable() }
        },
        |delay| {
            waits.borrow_mut().push(delay.as_secs());
            Ok(())
        },
    );

    assert_eq!(result, Ok(()));
    assert_eq!(*waits.borrow(), [5, 10, 20, 40, 80, 160, 300, 300]);
}

#[test]
fn a_refusal_ends_it() {
    let result = verify("Fake", || Err(DnsError::Refused("no".into())), |_| panic!("waited"));

    assert_eq!(result, Err(StartupError::Refused("no".into())));
}

#[test]
fn stops_while_waiting() {
    let result = verify("Fake", unavailable, |_| Err(Stop { signal: 15 }));

    assert_eq!(result, Err(StartupError::Stopped(Stop { signal: 15 })));
}
