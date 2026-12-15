mod ports;
mod sync;

pub use ports::{DnsError, DnsProvider, DnsRecord, IpSource};
pub use sync::DnsSync;
