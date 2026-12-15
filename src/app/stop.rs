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
        let mut signals = Signals::new([SIGTERM, SIGINT])?;
        let (sender, receiver) = mpsc::channel();
        thread::spawn(move || {
            if let Some(signal) = signals.forever().next() {
                let stop = Stop { signal };
                let exit_code = stop.exit_code();
                let _ = sender.send(stop);
                thread::sleep(GRACE_PERIOD);
                process::exit(exit_code);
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
