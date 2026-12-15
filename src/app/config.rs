use super::cron::Cron;
use super::env::{Env, read_file};
use crate::adapters::http::Http;
use crate::adapters::{DnsProviderConfig, cloudflare};
use jiff::ZonedDateTime;
use std::time::Duration;
use ureq::http::Uri;

#[cfg(test)]
mod tests;

const DNS_RECORDS: &str = "ELEPHLINK_DNS_RECORDS";
const REFRESH_INTERVAL: &str = "ELEPHLINK_REFRESH_INTERVAL_SECONDS";
const DNS_TIMEOUT: &str = "ELEPHLINK_DNS_TIMEOUT_SECONDS";
const CLOUDFLARE_KEY: &str = "ELEPHLINK_CLOUDFLARE_KEY";
const CLOUDFLARE_ZONE_ID: &str = "ELEPHLINK_CLOUDFLARE_ZONE_ID";
const IP_SERVICES: &str = "ELEPHLINK_IP_SERVICES";
const IP_TIMEOUT: &str = "ELEPHLINK_IP_TIMEOUT_SECONDS";
const CRON_EXPRESSION: &str = "ELEPHLINK_CRON_EXPRESSION";
const CERTIFICATE_FILE: &str = "SSL_CERT_FILE";

const DEFAULT_IP_SERVICES: [&str; 3] = ["https://api.ipify.org", "https://ipv4.icanhazip.com", "https://ipinfo.io/ip"];
const DEFAULT_CRON_EXPRESSION: &str = "*/5 * * * *";
const DEFAULT_TIMEOUT_SECONDS: u64 = 5;
const DEFAULT_REFRESH_SECONDS: u64 = 3600;

pub struct Config {
    pub provider: DnsProviderConfig,
    pub records: Vec<String>,
    pub refresh_interval: Duration,
    pub ip_services: Vec<String>,
    pub ip_timeout: Duration,
    pub cron: Cron,
    pub http: Http,
}

impl Config {
    /// Builds the configuration from environment variables. An error names the variable that is missing or invalid.
    pub fn load(lookup: &dyn Fn(&str) -> Option<String>, now: &ZonedDateTime) -> Result<Self, String> {
        let env = Env::new(lookup);
        Ok(Self {
            records: env.required_list(DNS_RECORDS)?,
            provider: DnsProviderConfig::Cloudflare(cloudflare::Config {
                token: env.required(CLOUDFLARE_KEY)?,
                zone_id: env.required(CLOUDFLARE_ZONE_ID)?,
                timeout: env.seconds(DNS_TIMEOUT, DEFAULT_TIMEOUT_SECONDS)?,
            }),
            refresh_interval: env.seconds(REFRESH_INTERVAL, DEFAULT_REFRESH_SECONDS)?,
            ip_services: ip_services(&env)?,
            ip_timeout: env.seconds(IP_TIMEOUT, DEFAULT_TIMEOUT_SECONDS)?,
            cron: schedule(&env, now)?,
            http: http(lookup)?,
        })
    }
}

fn ip_services(env: &Env) -> Result<Vec<String>, String> {
    let services = env.list(IP_SERVICES, &DEFAULT_IP_SERVICES)?;
    for service in &services {
        let uri: Uri =
            service.parse().map_err(|error| format!("'{IP_SERVICES}' has an invalid URL '{service}': {error}."))?;
        if !matches!(uri.scheme_str(), Some("http" | "https")) || uri.host().is_none_or(str::is_empty) {
            return Err(format!(
                "'{IP_SERVICES}' has an invalid URL '{service}': use an http or https URL with a host."
            ));
        }
    }
    Ok(services)
}

fn schedule(env: &Env, now: &ZonedDateTime) -> Result<Cron, String> {
    let expression = env.text(CRON_EXPRESSION, DEFAULT_CRON_EXPRESSION)?;
    let cron = Cron::parse(&expression)
        .map_err(|error| format!("'{CRON_EXPRESSION}' is not a valid cron expression '{expression}': {error}."))?;
    if cron.next_after(now).is_none() {
        return Err(format!("'{CRON_EXPRESSION}' never runs: '{expression}' matches no date."));
    }
    Ok(cron)
}

fn http(lookup: &dyn Fn(&str) -> Option<String>) -> Result<Http, String> {
    match lookup(CERTIFICATE_FILE).filter(|path| !path.trim().is_empty()) {
        None => Ok(Http::new()),
        Some(path) => Http::with_certificates(&read_file(CERTIFICATE_FILE, path.trim())?)
            .ok_or_else(|| format!("The file '{path}' set in '{CERTIFICATE_FILE}' has no certificates.")),
    }
}
