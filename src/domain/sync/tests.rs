use super::*;
use crate::domain::DnsRecord;
use std::cell::RefCell;
use std::collections::HashMap;
use std::rc::Rc;

const HOME: &str = "home.example.com";
const NAS: &str = "nas.example.com";
const OLD: Ipv4Addr = Ipv4Addr::new(203, 0, 113, 1);
const NEW: Ipv4Addr = Ipv4Addr::new(203, 0, 113, 2);
const REFRESH: Duration = Duration::from_secs(3600);

#[derive(Default)]
struct World {
    ip: Option<Ipv4Addr>,
    records: HashMap<String, String>,
    unavailable: Vec<String>,
    refuses_updates: bool,
    lookups: Vec<String>,
    updates: Vec<(String, Ipv4Addr)>,
}

#[derive(Clone, Default)]
struct Fake(Rc<RefCell<World>>);

impl Fake {
    fn set_record(&self, name: &str, ip: Ipv4Addr) {
        self.0.borrow_mut().records.insert(name.into(), ip.to_string());
    }

    fn take_lookups(&self) -> Vec<String> {
        std::mem::take(&mut self.0.borrow_mut().lookups)
    }

    fn take_updates(&self) -> Vec<(String, Ipv4Addr)> {
        std::mem::take(&mut self.0.borrow_mut().updates)
    }
}

impl IpSource for Fake {
    fn current_ip(&self) -> Option<Ipv4Addr> {
        self.0.borrow().ip
    }
}

impl DnsProvider for Fake {
    fn name(&self) -> &'static str {
        "Fake"
    }

    fn find_record(&self, name: &str) -> Result<Option<DnsRecord>, DnsError> {
        let mut world = self.0.borrow_mut();
        world.lookups.push(name.into());
        if world.unavailable.iter().any(|unavailable| unavailable == name) {
            return Err(DnsError::Unavailable("down".into()));
        }
        Ok(world.records.get(name).map(|content| DnsRecord { id: name.into(), content: content.clone() }))
    }

    fn update_record(&self, record: &DnsRecord, ip: Ipv4Addr) -> Result<(), DnsError> {
        let mut world = self.0.borrow_mut();
        world.updates.push((record.id.clone(), ip));
        if world.refuses_updates {
            return Err(DnsError::Refused("no".into()));
        }
        world.records.insert(record.id.clone(), ip.to_string());
        Ok(())
    }
}

fn setup() -> (Fake, DnsSync) {
    let fake = Fake::default();
    fake.0.borrow_mut().ip = Some(NEW);
    fake.set_record(HOME, NEW);
    fake.set_record(NAS, NEW);
    let sync = DnsSync::new(vec![HOME.into(), NAS.into()], REFRESH, Box::new(fake.clone()), Box::new(fake.clone()));
    (fake, sync)
}

#[test]
fn verify_passes_when_every_record_exists() {
    let (fake, sync) = setup();

    assert_eq!(sync.verify_records(), Ok(()));
    assert_eq!(fake.take_lookups(), [HOME, NAS]);
}

#[test]
fn verify_refuses_a_missing_record() {
    let (fake, sync) = setup();
    fake.0.borrow_mut().records.remove(NAS);

    assert_eq!(
        sync.verify_records(),
        Err(DnsError::Refused("Record 'nas.example.com' does not exist. Please create one first.".into()))
    );
}

#[test]
fn verify_passes_on_provider_errors() {
    let (fake, sync) = setup();
    fake.0.borrow_mut().unavailable.push(HOME.into());

    assert_eq!(sync.verify_records(), Err(DnsError::Unavailable("down".into())));
}

#[test]
fn updates_only_records_on_another_ip() {
    let (fake, mut sync) = setup();
    fake.set_record(HOME, OLD);

    sync.sync(Instant::now());

    assert_eq!(fake.take_updates(), [(HOME.into(), NEW)]);
}

#[test]
fn same_ip_before_the_refresh_skips_the_provider() {
    let (fake, mut sync) = setup();
    let start = Instant::now();
    sync.sync(start);
    fake.take_lookups();

    sync.sync(start + REFRESH - Duration::from_secs(1));

    assert!(fake.take_lookups().is_empty());
}

#[test]
fn records_are_checked_again_at_the_refresh_interval() {
    let (fake, mut sync) = setup();
    let start = Instant::now();
    sync.sync(start);
    fake.set_record(HOME, OLD);

    sync.sync(start + REFRESH);

    assert_eq!(fake.take_updates(), [(HOME.into(), NEW)]);
}

#[test]
fn an_ip_change_syncs_straight_away() {
    let (fake, mut sync) = setup();
    let start = Instant::now();
    sync.sync(start);
    fake.0.borrow_mut().ip = Some(OLD);

    sync.sync(start);

    assert_eq!(fake.take_updates(), [(HOME.into(), OLD), (NAS.into(), OLD)]);
}

#[test]
fn a_refused_update_is_retried_on_the_next_run() {
    let (fake, mut sync) = setup();
    let start = Instant::now();
    fake.set_record(HOME, OLD);
    fake.0.borrow_mut().refuses_updates = true;
    sync.sync(start);
    assert_eq!(fake.take_updates(), [(HOME.into(), NEW)]);

    sync.sync(start);

    assert_eq!(fake.take_updates(), [(HOME.into(), NEW)]);
}

#[test]
fn a_missing_record_is_retried_on_the_next_run() {
    let (fake, mut sync) = setup();
    let start = Instant::now();
    fake.0.borrow_mut().records.remove(HOME);
    sync.sync(start);
    fake.set_record(HOME, OLD);

    sync.sync(start);

    assert_eq!(fake.take_updates(), [(HOME.into(), NEW)]);
}

#[test]
fn one_failing_record_does_not_stop_the_others() {
    let (fake, mut sync) = setup();
    fake.0.borrow_mut().unavailable.push(HOME.into());
    fake.set_record(NAS, OLD);

    sync.sync(Instant::now());

    assert_eq!(fake.take_updates(), [(NAS.into(), NEW)]);
}

#[test]
fn an_unknown_ip_keeps_the_last_sync() {
    let (fake, mut sync) = setup();
    let start = Instant::now();
    sync.sync(start);
    fake.take_lookups();

    fake.0.borrow_mut().ip = None;
    sync.sync(start);
    fake.0.borrow_mut().ip = Some(NEW);
    sync.sync(start);

    assert!(fake.take_lookups().is_empty());
}
