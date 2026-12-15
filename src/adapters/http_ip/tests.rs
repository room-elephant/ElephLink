use super::*;
use mockito::Server;
use std::net::TcpListener;

const IP: Ipv4Addr = Ipv4Addr::new(203, 0, 113, 7);

fn source(services: Vec<String>) -> HttpIpSource {
    HttpIpSource::new(services, Duration::from_secs(1), &Http::new())
}

fn ask(status: usize, body: &str) -> Result<Ipv4Addr, String> {
    let mut server = Server::new();
    server.mock("GET", "/ip").with_status(status).with_body(body).create();
    source(vec![]).ask(&format!("{}/ip", server.url()))
}

#[test]
fn reads_the_address_around_whitespace() {
    assert_eq!(ask(200, " 203.0.113.7\n"), Ok(IP));
}

#[test]
fn refuses_answers_that_are_not_an_ipv4_address() {
    for body in ["", "<html>", "2001:db8::1", "203.0.113", "203.0.113.256", "203.0.113.7 extra"] {
        let reason = ask(200, body).unwrap_err();
        assert!(reason.contains("did not answer with an IPv4 address"), "{reason}");
    }
}

#[test]
fn refuses_other_statuses_and_redirects() {
    for status in [301, 404, 503] {
        let reason = ask(status, "203.0.113.7").unwrap_err();
        assert!(reason.contains(&format!("answered with HTTP status {status}")), "{reason}");
    }
}

#[test]
fn refuses_an_endless_answer() {
    assert!(ask(200, &"1".repeat(100_000)).is_err());
}

#[test]
fn reports_a_timeout() {
    let silent = TcpListener::bind("127.0.0.1:0").unwrap();

    let reason = source(vec![]).ask(&format!("http://{}", silent.local_addr().unwrap())).unwrap_err();

    assert!(reason.contains("did not answer within 1 seconds"), "{reason}");
}

#[test]
fn uses_the_first_service_that_works() {
    let mut server = Server::new();
    server.mock("GET", "/down").with_status(503).create();
    server.mock("GET", "/up").with_body("203.0.113.7").create();
    let unused = server.mock("GET", "/unused").expect(0).create();

    let url = server.url();
    let ip = source(vec![format!("{url}/down"), format!("{url}/up"), format!("{url}/unused")]).current_ip();

    assert_eq!(ip, Some(IP));
    unused.assert();
}

#[test]
fn has_no_address_when_every_service_fails() {
    let mut server = Server::new();
    server.mock("GET", "/down").with_status(503).create();

    assert_eq!(source(vec![format!("{}/down", server.url())]).current_ip(), None);
}
