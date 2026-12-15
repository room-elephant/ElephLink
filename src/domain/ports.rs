use std::fmt;
use std::net::Ipv4Addr;

/// Reads and updates `A` records on a DNS provider.
pub trait DnsProvider {
    /// The provider's name as shown in the logs.
    fn name(&self) -> &'static str;

    /// Finds the record with the given fully qualified name, or `None` if there is none.
    ///
    /// A name with more than one record is refused.
    fn find_record(&self, name: &str) -> Result<Option<DnsRecord>, DnsError>;

    /// Points the record at the given address and leaves its other fields as they are.
    fn update_record(&self, record: &DnsRecord, ip: Ipv4Addr) -> Result<(), DnsError>;
}

/// Finds the external IPv4 address of the network this application runs in.
pub trait IpSource {
    fn current_ip(&self) -> Option<Ipv4Addr>;
}

#[derive(Clone, Debug, PartialEq)]
pub struct DnsRecord {
    /// The provider's handle for this record, opaque to the domain.
    pub id: String,
    pub content: String,
}

#[derive(Debug, PartialEq)]
pub enum DnsError {
    /// The request failed in a way that may pass on a later attempt.
    Unavailable(String),
    /// The provider refused the request, so trying again without a change will not help.
    Refused(String),
}

impl fmt::Display for DnsError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            DnsError::Unavailable(reason) | DnsError::Refused(reason) => f.write_str(reason),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn errors_read_as_their_reason() {
        assert_eq!(DnsError::Unavailable("down".into()).to_string(), "down");
        assert_eq!(DnsError::Refused("no".into()).to_string(), "no");
    }
}
