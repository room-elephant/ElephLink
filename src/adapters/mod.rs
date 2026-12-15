pub mod cloudflare;
pub mod http;
pub mod http_ip;

use crate::domain::DnsProvider;
use http::Http;

/// The DNS provider to use, with its settings. Each provider adds a variant here and an adapter next to this file.
pub enum DnsProviderConfig {
    Cloudflare(cloudflare::Config),
}

pub fn dns_provider(config: DnsProviderConfig, http: &Http) -> Box<dyn DnsProvider> {
    match config {
        DnsProviderConfig::Cloudflare(config) => {
            Box::new(cloudflare::Cloudflare::new(config, http, cloudflare::API_URL))
        }
    }
}
