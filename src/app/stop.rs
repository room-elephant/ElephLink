use signal_hook::consts::{SIGINT, SIGTERM};
use signal_hook::iterator::Signals;
use std::sync::mpsc::{self, Receiver, RecvTimeoutError};
use std::time::Duration;
use std::{io, process, thread};

const GRACE_PERIOD: Duration = Duration::from_secs(1);

/// The application was asked to stop by a signal.
#[derive(Debug, PartialEq)]
pub struct Stop {
    pub signal: i32,
}

impl Stop {
    pub fn exit_code(&self) -> i32 {
        128 + self.signal
    }
}

/// Waits that end early when the application is asked to stop.
pub struct StopListener(Receiver<Stop>);

impl StopListener {
    /// Listens for SIGTERM and SIGINT. A run in progress gets one second to finish before the process exits.
    pub fn install() -> io::Result<Self> {
        Self::listen(GRACE_PERIOD, |code| process::exit(code))
    }

    fn listen(grace_period: Duration, exit: impl FnOnce(i32) + Send + 'static) -> io::Result<Self> {
        let mut signals = Signals::new([SIGTERM, SIGINT])?;
        let (sender, receiver) = mpsc::channel();
        thread::spawn(move || {
            if let Some(signal) = signals.forever().next() {
                let stop = Stop { signal };
                let exit_code = stop.exit_code();
                let _ = sender.send(stop);
                thread::sleep(grace_period);
                exit(exit_code);
            }
        });
        Ok(Self(receiver))
    }

    pub fn wait(&self, duration: Duration) -> Result<(), Stop> {
        match self.0.recv_timeout(duration) {
            Ok(stop) => Err(stop),
            Err(RecvTimeoutError::Timeout) => Ok(()),
            Err(RecvTimeoutError::Disconnected) => {
                thread::sleep(duration);
                Ok(())
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use signal_hook::low_level::raise;
    use std::time::Instant;

    const GRACE: Duration = Duration::from_millis(300);
    const LONG: Duration = Duration::from_secs(10);

    #[test]
    fn a_signal_ends_the_wait_and_exits_after_the_grace_period() {
        let (exit, exited) = mpsc::channel();
        let listener = StopListener::listen(GRACE, move |code| exit.send(code).unwrap()).unwrap();
        assert_eq!(listener.wait(Duration::from_millis(1)), Ok(()));

        let asked = Instant::now();
        raise(SIGTERM).unwrap();

        assert_eq!(listener.wait(LONG), Err(Stop { signal: SIGTERM }));
        assert!(asked.elapsed() < GRACE, "the wait did not end early");
        assert_eq!(exited.recv_timeout(LONG), Ok(143));
        assert!(asked.elapsed() >= GRACE, "a run in progress got no time to finish");
    }
}
