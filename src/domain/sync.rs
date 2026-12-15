use super::{DnsError, DnsProvider, IpSource};
use std::net::Ipv4Addr;
use std::time::{Duration, Instant};

#[cfg(test)]
mod tests;

/// Keeps the configured DNS records pointing at the external IP address.
///
/// It remembers the last run in which every record was confirmed to use the external IP, so later runs skip the DNS
/// provider until the IP changes or the refresh interval passes.
pub struct DnsSync {
    records: Vec<String>,
    refresh_interval: Duration,
    dns: Box<dyn DnsProvider>,
    ips: Box<dyn IpSource>,
    last_sync: Option<(Ipv4Addr, Instant)>,
}

impl DnsSync {
    pub fn new(
        records: Vec<String>,
        refresh_interval: Duration,
        dns: Box<dyn DnsProvider>,
        ips: Box<dyn IpSource>,
    ) -> Self {
        Self { records, refresh_interval, dns, ips, last_sync: None }
    }

    pub fn provider_name(&self) -> &'static str {
        self.dns.name()
    }

    /// Checks that every configured record exists.
    pub fn verify_records(&self) -> Result<(), DnsError> {
        for name in &self.records {
            if self.dns.find_record(name)?.is_none() {
                return Err(DnsError::Refused(format!("Record '{name}' does not exist. Please create one first.")));
            }
        }
        Ok(())
    }

    /// Makes every record point to the external IP. Failures are logged and retried on the next run.
    pub fn sync(&mut self, now: Instant) {
        let Some(ip) = self.ips.current_ip() else {
            log::warn!("Unable to fetch external IP.");
            return;
        };
        match self.last_sync {
            Some((last_ip, synced_at)) if last_ip == ip => {
                log::debug!("External IP address is still {ip}.");
                if now.duration_since(synced_at) < self.refresh_interval {
                    log::debug!("Refresh not due. Skipping the {} check.", self.dns.name());
                    return;
                }
            }
            _ => log::info!("Current external IP address is {ip}."),
        }

        let mut all_synced = true;
        for name in &self.records {
            if let Err(error) = self.sync_record(name, ip) {
                all_synced = false;
                log::warn!("Could not update {} record '{name}' to use ip {ip}: {error}", self.dns.name());
            }
        }
        self.last_sync = all_synced.then_some((ip, now));
        if !all_synced {
            log::warn!("Not all records are using ip {ip}. Retrying on next execution.");
        }
    }

    fn sync_record(&self, name: &str, ip: Ipv4Addr) -> Result<(), DnsError> {
        let provider = self.dns.name();
        let record = self
            .dns
            .find_record(name)?
            .ok_or_else(|| DnsError::Refused("it no longer exists. Please create it again.".into()))?;
        if record.content == ip.to_string() {
            log::debug!("{provider} record '{name}' already uses ip {ip}.");
            return Ok(());
        }
        self.dns.update_record(&record, ip)?;
        log::info!("Successfully updated {provider} record '{name}' to use ip {ip} instead of {}.", record.content);
        Ok(())
    }
}
