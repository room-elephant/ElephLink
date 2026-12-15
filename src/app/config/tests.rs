use super::*;
use std::collections::HashMap;

fn load(changes: &[(&str, &str)]) -> Result<Config, String> {
    let mut variables = HashMap::from([
        ("ELEPHLINK_CLOUDFLARE_KEY", "token"),
        ("ELEPHLINK_CLOUDFLARE_ZONE_ID", "zone"),
        ("ELEPHLINK_DNS_RECORDS", "home.example.com, nas.example.com"),
    ]);
    variables.extend(changes.iter().copied());
    Config::load(
        &|name| variables.get(name).map(|value| value.to_string()),
        &"2026-01-01T12:00:00+00:00[UTC]".parse().unwrap(),
    )
}

#[track_caller]
fn assert_refused(name: &str, value: &str, reason: &str) {
    let error = load(&[(name, value)]).err().unwrap_or_else(|| panic!("'{value}' was accepted"));
    assert!(error.contains(name) && error.contains(reason), "{error}");
}

#[test]
fn defaults() {
    let config = load(&[]).unwrap();

    let DnsProviderConfig::Cloudflare(cloudflare) = config.provider;
    assert_eq!(cloudflare.token, "token");
    assert_eq!(cloudflare.zone_id, "zone");
    assert_eq!(cloudflare.timeout, Duration::from_secs(5));
    assert_eq!(config.records, ["home.example.com", "nas.example.com"]);
    assert_eq!(config.refresh_interval, Duration::from_secs(3600));
    assert_eq!(config.ip_services, ["https://api.ipify.org", "https://ipv4.icanhazip.com", "https://ipinfo.io/ip"]);
    assert_eq!(config.ip_timeout, Duration::from_secs(5));
    assert_eq!(config.cron.expression(), "*/5 * * * *");
}

#[test]
fn every_setting_can_be_changed() {
    let config = load(&[
        ("ELEPHLINK_DNS_TIMEOUT_SECONDS", "2"),
        ("ELEPHLINK_REFRESH_INTERVAL_SECONDS", "60"),
        ("ELEPHLINK_IP_SERVICES", "HTTP://a.example/ip,https://b.example:8443"),
        ("ELEPHLINK_IP_TIMEOUT_SECONDS", "3"),
        ("ELEPHLINK_CRON_EXPRESSION", "0 * * * *"),
    ])
    .unwrap();

    let DnsProviderConfig::Cloudflare(cloudflare) = config.provider;
    assert_eq!(cloudflare.timeout, Duration::from_secs(2));
    assert_eq!(config.refresh_interval, Duration::from_secs(60));
    assert_eq!(config.ip_services, ["HTTP://a.example/ip", "https://b.example:8443"]);
    assert_eq!(config.ip_timeout, Duration::from_secs(3));
    assert_eq!(config.cron.expression(), "0 * * * *");
}

#[test]
fn required_settings_are_named() {
    for name in ["ELEPHLINK_CLOUDFLARE_KEY", "ELEPHLINK_CLOUDFLARE_ZONE_ID", "ELEPHLINK_DNS_RECORDS"] {
        assert_refused(name, "", "is required");
    }
}

#[test]
fn a_schedule_must_parse_and_run_at_least_once() {
    assert_refused("ELEPHLINK_CRON_EXPRESSION", "every day", "every day");
    assert_refused("ELEPHLINK_CRON_EXPRESSION", "0 0 30 2 *", "never");
}

#[test]
fn ip_services_must_be_web_urls() {
    for url in ["ftp://a.example", "a.example", "/ip", "https://", "https://a b"] {
        assert_refused("ELEPHLINK_IP_SERVICES", url, "invalid URL");
    }
}

#[test]
fn a_certificate_file_must_hold_certificates() {
    assert_refused("SSL_CERT_FILE", "/does/not/exist", "Could not read the file '/does/not/exist'");
    assert_refused("SSL_CERT_FILE", "Cargo.toml", "has no certificates");
}
