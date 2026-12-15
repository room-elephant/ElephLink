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

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Duration;

    #[test]
    fn builds_the_configured_provider() {
        let config =
            cloudflare::Config { token: "token".into(), zone_id: "zone".into(), timeout: Duration::from_secs(1) };

        assert_eq!(dns_provider(DnsProviderConfig::Cloudflare(config), &Http::new()).name(), "Cloudflare");
    }
}
