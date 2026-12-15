use super::http::Http;
use crate::domain::{DnsError, DnsProvider, DnsRecord};
use serde::Deserialize;
use serde::de::{DeserializeOwned, IgnoredAny};
use serde_json::json;
use std::net::Ipv4Addr;
use std::time::Duration;
use ureq::config::IpFamily;
use ureq::http::{Response, StatusCode};
use ureq::{Agent, Body, Error};

#[cfg(test)]
mod tests;

pub const API_URL: &str = "https://api.cloudflare.com/client/v4";

pub struct Config {
    pub token: String,
    pub zone_id: String,
    pub timeout: Duration,
}

pub struct Cloudflare {
    agent: Agent,
    records_url: String,
    authorization: String,
    timeout: Duration,
}

impl Cloudflare {
    pub fn new(config: Config, http: &Http, api_url: &str) -> Self {
        Self {
            agent: http.agent(config.timeout, IpFamily::Any),
            records_url: format!("{api_url}/zones/{}/dns_records", config.zone_id),
            authorization: format!("Bearer {}", config.token),
            timeout: config.timeout,
        }
    }

    fn read<T: DeserializeOwned>(&self, response: Result<Response<Body>, Error>) -> Result<Option<T>, DnsError> {
        let mut response = response.map_err(|error| self.describe(error))?;
        let status = response.status();
        if status == StatusCode::TOO_MANY_REQUESTS || status.is_server_error() {
            return Err(DnsError::Unavailable(format!("Cloudflare answered with HTTP status {}.", status.as_u16())));
        }
        let body = response.body_mut().read_to_string().map_err(|error| self.describe(error))?;
        if status == StatusCode::UNAUTHORIZED || status == StatusCode::FORBIDDEN {
            let errors = serde_json::from_str::<Answer<IgnoredAny>>(&body)
                .map_or_else(|_| "response was not JSON".into(), |answer| answer.describe_errors());
            return Err(DnsError::Refused(format!(
                "Cloudflare rejected the credentials (HTTP {}): {errors}. Check the API token and the zone identifier.",
                status.as_u16()
            )));
        }
        let answer: Answer<T> = serde_json::from_str(&body)
            .map_err(|error| DnsError::Unavailable(format!("Could not read Cloudflare's answer: {error}")))?;
        if !answer.success {
            return Err(DnsError::Refused(format!("Cloudflare refused the request: {}.", answer.describe_errors())));
        }
        Ok(answer.result)
    }

    fn describe(&self, error: Error) -> DnsError {
        match error {
            Error::Timeout(_) => {
                DnsError::Unavailable(format!("Cloudflare did not answer within {} seconds.", self.timeout.as_secs()))
            }
            Error::Http(_) | Error::BadUri(_) => {
                DnsError::Refused("The API token or the zone identifier has characters that cannot be sent.".into())
            }
            error => DnsError::Unavailable(format!("Could not reach Cloudflare: {error}")),
        }
    }
}

#[derive(Deserialize)]
struct Answer<T> {
    #[serde(default)]
    success: bool,
    errors: Option<Vec<ApiError>>,
    result: Option<T>,
}

#[derive(Deserialize)]
struct ApiError {
    #[serde(default)]
    code: i64,
    #[serde(default)]
    message: String,
}

#[derive(Deserialize)]
struct ApiRecord {
    id: String,
    content: String,
}

impl<T> Answer<T> {
    fn describe_errors(&self) -> String {
        match self.errors.as_deref() {
            None | Some([]) => "no error details returned".into(),
            Some(errors) => errors
                .iter()
                .map(|error| format!("{} (code {})", error.message, error.code))
                .collect::<Vec<_>>()
                .join("; "),
        }
    }
}

impl DnsProvider for Cloudflare {
    fn name(&self) -> &'static str {
        "Cloudflare"
    }

    fn find_record(&self, name: &str) -> Result<Option<DnsRecord>, DnsError> {
        let response = self
            .agent
            .get(&self.records_url)
            .query("type", "A")
            .query("name", name)
            .header("Authorization", &self.authorization)
            .call();
        let mut records = self.read::<Vec<ApiRecord>>(response)?.unwrap_or_default();
        if records.len() > 1 {
            return Err(DnsError::Refused(format!(
                "'{name}' has {} A records; ElephLink can only manage a name with exactly one.",
                records.len()
            )));
        }
        Ok(records.pop().map(|record| DnsRecord { id: record.id, content: record.content }))
    }

    fn update_record(&self, record: &DnsRecord, ip: Ipv4Addr) -> Result<(), DnsError> {
        let response = self
            .agent
            .patch(format!("{}/{}", self.records_url, record.id))
            .header("Authorization", &self.authorization)
            .header("Content-Type", "application/json")
            .send_json(json!({ "content": ip }));
        self.read::<IgnoredAny>(response).map(|_| ())
    }
}
