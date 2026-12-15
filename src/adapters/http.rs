use std::time::Duration;
use ureq::Agent;
use ureq::config::IpFamily;
use ureq::tls::{Certificate, PemItem, RootCerts, TlsConfig, parse_pem};

/// Builds HTTP clients that share the same trusted certificates.
pub struct Http {
    tls: TlsConfig,
}

impl Http {
    /// Trusts Mozilla's root certificates, which are built into the binary.
    pub fn new() -> Self {
        Self::trusting(RootCerts::WebPki)
    }

    /// Trusts only the certificates in the PEM text, or returns `None` if it holds none.
    pub fn with_certificates(pem: &str) -> Option<Self> {
        let certificates: Vec<Certificate<'static>> = parse_pem(pem.as_bytes())
            .filter_map(|item| match item {
                Ok(PemItem::Certificate(certificate)) => Some(certificate),
                _ => None,
            })
            .collect();
        (!certificates.is_empty()).then(|| Self::trusting(RootCerts::new_with_certs(&certificates)))
    }

    fn trusting(roots: RootCerts) -> Self {
        let tls = TlsConfig::builder().root_certs(roots).build();
        Self { tls }
    }

    /// Error statuses and redirects are returned as they are, and proxy environment variables are ignored.
    pub fn agent(&self, timeout: Duration, ip_family: IpFamily) -> Agent {
        Agent::config_builder()
            .tls_config(self.tls.clone())
            .timeout_global(Some(timeout))
            .ip_family(ip_family)
            .http_status_as_error(false)
            .max_redirects(0)
            .proxy(None)
            .user_agent("elephlink")
            .build()
            .into()
    }
}
