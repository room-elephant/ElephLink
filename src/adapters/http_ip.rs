use super::http::Http;
use crate::domain::IpSource;
use std::net::Ipv4Addr;
use std::time::Duration;
use ureq::config::IpFamily;
use ureq::{Agent, Error};

#[cfg(test)]
mod tests;

const MAX_ANSWER_BYTES: u64 = 1024;

/// Asks web services for the external IP, in order, until one answers with an IPv4 address.
pub struct HttpIpSource {
    agent: Agent,
    services: Vec<String>,
    timeout: Duration,
}

impl HttpIpSource {
    pub fn new(services: Vec<String>, timeout: Duration, http: &Http) -> Self {
        Self { agent: http.agent(timeout, IpFamily::Ipv4Only), services, timeout }
    }

    fn ask(&self, service: &str) -> Result<Ipv4Addr, String> {
        let mut response = self.agent.get(service).call().map_err(|error| self.describe(service, error))?;
        if !response.status().is_success() {
            return Err(format!("{service} answered with HTTP status {}.", response.status().as_u16()));
        }
        let body = response
            .body_mut()
            .with_config()
            .limit(MAX_ANSWER_BYTES)
            .read_to_string()
            .map_err(|error| self.describe(service, error))?;
        body.trim().parse().map_err(|_| format!("{service} did not answer with an IPv4 address."))
    }

    fn describe(&self, service: &str, error: Error) -> String {
        match error {
            Error::Timeout(_) => format!("{service} did not answer within {} seconds.", self.timeout.as_secs()),
            error => format!("Could not fetch the current IP from {service}: {error}"),
        }
    }
}

impl IpSource for HttpIpSource {
    fn current_ip(&self) -> Option<Ipv4Addr> {
        self.services.iter().find_map(|service| self.ask(service).inspect_err(|reason| log::warn!("{reason}")).ok())
    }
}
