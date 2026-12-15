use super::*;
use mockito::{Matcher, Server, ServerGuard};
use std::net::TcpListener;

const RECORDS: &str = "/zones/zone123/dns_records";
const NAME: &str = "home.example.com";
const IP: Ipv4Addr = Ipv4Addr::new(203, 0, 113, 2);

fn cloudflare(api_url: &str) -> Cloudflare {
    let config = Config { token: "secret-token".into(), zone_id: "zone123".into(), timeout: Duration::from_secs(1) };
    Cloudflare::new(config, &Http::new(), api_url)
}

fn find(status: usize, body: &str) -> Result<Option<DnsRecord>, DnsError> {
    let mut server = Server::new();
    server.mock("GET", Matcher::Any).with_status(status).with_body(body).create();
    cloudflare(&server.url()).find_record(NAME)
}

fn update(server: &ServerGuard) -> Result<(), DnsError> {
    let record = DnsRecord { id: "rec-1".into(), content: "1.1.1.1".into() };
    cloudflare(&server.url()).update_record(&record, IP)
}

fn refused(result: Result<Option<DnsRecord>, DnsError>) -> String {
    match result {
        Err(DnsError::Refused(reason)) => reason,
        other => panic!("expected a refusal, got {other:?}"),
    }
}

fn unavailable(result: Result<Option<DnsRecord>, DnsError>) -> String {
    match result {
        Err(DnsError::Unavailable(reason)) => reason,
        other => panic!("expected a passing failure, got {other:?}"),
    }
}

#[test]
fn finds_a_record_by_name_with_the_token() {
    let mut server = Server::new();
    let mock = server
        .mock("GET", RECORDS)
        .match_query(Matcher::AllOf(vec![
            Matcher::UrlEncoded("type".into(), "A".into()),
            Matcher::UrlEncoded("name".into(), "a&b.example.com".into()),
        ]))
        .match_header("authorization", "Bearer secret-token")
        .with_body(
            r#"{"success": true, "errors": [], "messages": [], "result_info": {"count": 1},
                "result": [{"id": "rec-1", "name": "a&b.example.com", "type": "A", "content": "1.1.1.1",
                            "proxied": true, "ttl": 1}]}"#,
        )
        .create();

    let record = cloudflare(&server.url()).find_record("a&b.example.com");

    mock.assert();
    assert_eq!(record, Ok(Some(DnsRecord { id: "rec-1".into(), content: "1.1.1.1".into() })));
}

#[test]
fn an_unknown_name_has_no_record() {
    assert_eq!(find(200, r#"{"success": true, "result": []}"#), Ok(None));
    assert_eq!(find(200, r#"{"success": true, "result": null}"#), Ok(None));
}

#[test]
fn several_records_are_refused() {
    let body = r#"{"success": true, "result": [{"id": "1", "content": "1.1.1.1"}, {"id": "2", "content": "1.1.1.2"}]}"#;

    assert_eq!(
        refused(find(200, body)),
        "'home.example.com' has 2 A records; ElephLink can only manage a name with exactly one."
    );
}

#[test]
fn a_refused_request_gives_cloudflares_reasons() {
    let body =
        r#"{"success": false, "errors": [{"code": 7003, "message": "No route"}, {"code": 1, "message": "Bad"}]}"#;

    let reason = refused(find(400, body));

    assert!(reason.contains("No route (code 7003); Bad (code 1)"), "{reason}");
}

#[test]
fn rejected_credentials_are_refused() {
    for status in [401, 403] {
        let reason =
            refused(find(status, r#"{"success": false, "errors": [{"code": 10000, "message": "Auth error"}]}"#));

        assert!(reason.contains(&format!("(HTTP {status})")), "{reason}");
        assert!(reason.contains("Auth error (code 10000)"), "{reason}");
        assert!(reason.contains("Check the API token and the zone identifier"), "{reason}");
        assert!(!reason.contains("secret-token"), "{reason}");
    }
    assert!(refused(find(403, "<html>")).contains("response was not JSON"));
    assert!(refused(find(401, r#"{"errors": null}"#)).contains("no error details returned"));
}

#[test]
fn rate_limits_and_server_errors_may_pass() {
    for status in [429, 500, 503] {
        assert!(unavailable(find(status, "")).contains(&format!("HTTP status {status}")));
    }
}

#[test]
fn an_unreadable_answer_may_pass() {
    assert!(unavailable(find(200, "<html>")).contains("Could not read Cloudflare's answer"));
}

#[test]
fn a_refused_connection_may_pass() {
    let port = TcpListener::bind("127.0.0.1:0").unwrap().local_addr().unwrap().port();

    let reason = unavailable(cloudflare(&format!("http://127.0.0.1:{port}")).find_record(NAME));

    assert!(reason.contains("Could not reach Cloudflare"), "{reason}");
}

#[test]
fn a_timeout_may_pass() {
    let silent = TcpListener::bind("127.0.0.1:0").unwrap();

    let reason = unavailable(cloudflare(&format!("http://{}", silent.local_addr().unwrap())).find_record(NAME));

    assert!(reason.contains("did not answer within 1 seconds"), "{reason}");
}

#[test]
fn a_zone_or_token_that_cannot_be_sent_is_refused() {
    let config =
        |token: &str, zone: &str| Config { token: token.into(), zone_id: zone.into(), timeout: Duration::from_secs(1) };
    let server = Server::new();

    for config in [config("to\nken", "zone123"), config("token", "zone 123")] {
        let reason = refused(Cloudflare::new(config, &Http::new(), &server.url()).find_record(NAME));
        assert!(!reason.contains("to\nken"), "{reason}");
    }
}

#[test]
fn updates_only_the_content() {
    let mut server = Server::new();
    let mock = server
        .mock("PATCH", format!("{RECORDS}/rec-1").as_str())
        .match_header("authorization", "Bearer secret-token")
        .match_header("content-type", "application/json")
        .match_body(Matcher::JsonString(r#"{"content": "203.0.113.2"}"#.into()))
        .with_body(r#"{"success": true, "result": {}}"#)
        .create();

    let result = update(&server);

    mock.assert();
    assert_eq!(result, Ok(()));
}

#[test]
fn a_refused_update_gives_the_reason() {
    let mut server = Server::new();
    server
        .mock("PATCH", Matcher::Any)
        .with_status(400)
        .with_body(r#"{"success": false, "errors": [{"code": 9, "message": "Locked"}]}"#)
        .create();

    let Err(DnsError::Refused(reason)) = update(&server) else { panic!("expected a refusal") };

    assert!(reason.contains("Locked (code 9)"), "{reason}");
}

#[test]
fn an_incomplete_error_is_still_readable() {
    let reason = refused(find(403, r#"{"success": false, "errors": [{"code": 5}, {"message": "Bad"}]}"#));

    assert!(reason.contains(" (code 5); Bad (code 0)"), "{reason}");
}
