//! Runs the ElephLink image next to a WireMock server that answers as Cloudflare and as the IP services.
//!
//! The image is named by the `ELEPHLINK_IMAGE` environment variable.

use serde_json::{Value, json};
use std::thread;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};
use testcontainers::core::{ExecCommand, NetworkAttachment, WaitFor};
use testcontainers::runners::SyncRunner;
use testcontainers::{Container, ContainerRequest, GenericImage, ImageExt};

const TOKEN: &str = "component-token";
const HOME: &str = "home.example.com";
const NAS: &str = "nas.example.com";
const RECORDS_PATH: &str = "/client/v4/zones/zone123/dns_records";
const FIRST_IP: &str = "203.0.113.10";
const SECOND_IP: &str = "203.0.113.20";
const SOON: Duration = Duration::from_secs(30);
const NEXT_SCHEDULED_RUN: Duration = Duration::from_secs(90);
const KEYTOOL: &str = "keytool -storetype PKCS12 -storepass changeit -keystore /tmp/server.p12 -alias mock";

struct Mock {
    container: Container<GenericImage>,
    network: String,
    certificate: Vec<u8>,
}

impl Mock {
    fn start(name: &str) -> Self {
        let network = format!("elephlink-{name}-{}", SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos());
        let script = format!(
            "{KEYTOOL} -genkeypair -keyalg RSA -keysize 2048 -dname CN=api.cloudflare.com \
             -ext san=dns:api.cloudflare.com,dns:ip.mock -validity 2 \
             && exec /docker-entrypoint.sh --port 8080 --https-port 443 --https-keystore /tmp/server.p12 \
             --keystore-type PKCS12 --keystore-password changeit --key-manager-password changeit"
        );
        let container = GenericImage::new("wiremock/wiremock", "3.13.2")
            .with_entrypoint("sh")
            .with_exposed_port(8080.into())
            .with_wait_for(WaitFor::message_on_stdout("response-template"))
            .with_cmd(["-c", &script])
            .with_network(NetworkAttachment::new(&network).with_aliases(["api.cloudflare.com", "ip.mock"]))
            .start()
            .unwrap();
        let certificate = container
            .exec(ExecCommand::new(["sh", "-c", &format!("{KEYTOOL} -exportcert -rfc")]))
            .unwrap()
            .stdout_to_vec()
            .unwrap();
        Self { container, network, certificate }
    }

    fn admin(&self, path: &str, body: Value) -> Value {
        let port = self.container.get_host_port_ipv4(8080).unwrap();
        let mut response = ureq::post(format!("http://127.0.0.1:{port}/__admin/{path}")).send_json(body).unwrap();
        serde_json::from_str(&response.body_mut().read_to_string().unwrap()).unwrap_or_default()
    }

    fn stub(&self, request: Value, status: u16, body: &str) {
        self.admin("mappings", json!({ "request": request, "response": { "status": status, "body": body } }));
    }

    fn stub_list(&self, status: u16, body: &str) {
        self.stub(json!({ "method": "GET", "urlPath": RECORDS_PATH }), status, body);
    }

    fn stub_records(&self, name: &str, records: Value) {
        self.stub(
            json!({ "method": "GET", "urlPath": RECORDS_PATH, "queryParameters": { "name": { "equalTo": name } } }),
            200,
            &json!({ "success": true, "errors": [], "messages": [], "result": records }).to_string(),
        );
    }

    fn stub_record(&self, name: &str, content: &str) {
        self.stub_records(
            name,
            json!([{ "id": name, "name": name, "type": "A", "content": content, "proxied": true, "ttl": 1 }]),
        );
    }

    fn stub_ip(&self, ip: &str) {
        self.stub(json!({ "urlPath": "/down" }), 503, "");
        self.stub(json!({ "method": "GET", "urlPath": "/up" }), 200, ip);
    }

    fn count(&self, request: Value) -> u64 {
        self.admin("requests/count", request)["count"].as_u64().unwrap()
    }

    fn updates(&self, name: &str, ip: &str) -> u64 {
        self.count(json!({
            "method": "PATCH",
            "urlPath": format!("{RECORDS_PATH}/{name}"),
            "headers": { "Authorization": { "equalTo": format!("Bearer {TOKEN}") } },
            "bodyPatterns": [{ "equalToJson": { "content": ip } }]
        }))
    }

    fn elephlink(&self) -> ContainerRequest<GenericImage> {
        self.untrusting()
            .with_env_var("SSL_CERT_FILE", "/certs/mock.pem")
            .with_copy_to("/certs/mock.pem", self.certificate.clone())
    }

    fn untrusting(&self) -> ContainerRequest<GenericImage> {
        image()
            .with_network(self.network.as_str())
            .with_env_var("ELEPHLINK_CLOUDFLARE_KEY", TOKEN)
            .with_env_var("ELEPHLINK_CLOUDFLARE_ZONE_ID", "zone123")
            .with_env_var("ELEPHLINK_DNS_RECORDS", format!("{HOME},{NAS}"))
            .with_env_var("ELEPHLINK_IP_SERVICES", "https://ip.mock/down,https://ip.mock/up")
            .with_env_var("ELEPHLINK_CRON_EXPRESSION", "* * * * *")
    }
}

fn image() -> GenericImage {
    let name = std::env::var("ELEPHLINK_IMAGE").unwrap_or_else(|_| "elephlink:latest".into());
    let (name, tag) = name.rsplit_once(':').expect("ELEPHLINK_IMAGE needs a tag");
    GenericImage::new(name, tag)
}

fn logs(container: &Container<GenericImage>) -> String {
    String::from_utf8(container.stdout_to_vec().unwrap()).unwrap()
}

#[track_caller]
fn await_log(container: &Container<GenericImage>, text: &str, timeout: Duration) {
    let deadline = Instant::now() + timeout;
    while !logs(container).contains(text) {
        assert!(Instant::now() < deadline, "'{text}' was not logged in {timeout:?}. Logs:\n{}", logs(container));
        thread::sleep(Duration::from_millis(200));
    }
}

#[track_caller]
fn assert_refuses_to_start(request: ContainerRequest<GenericImage>, reasons: &[&str]) -> String {
    let container = request.start().unwrap();
    let deadline = Instant::now() + SOON;
    while container.is_running().unwrap() {
        assert!(Instant::now() < deadline, "still running. Logs:\n{}", logs(&container));
        thread::sleep(Duration::from_millis(200));
    }
    let logs = logs(&container);
    assert_eq!(container.exit_code().unwrap(), Some(1), "{logs}");
    for reason in reasons {
        assert!(logs.contains(reason), "'{reason}' was not logged. Logs:\n{logs}");
    }
    logs
}

#[test]
#[ignore = "needs Docker and the ElephLink image"]
fn follows_the_external_ip_until_stopped() {
    let mock = Mock::start("story");
    mock.stub_list(503, "");
    let elephlink = mock.elephlink().with_env_var("TZ", "Pacific/Kiritimati").start().unwrap();

    await_log(&elephlink, "Retrying the configuration check", SOON);

    mock.stub_ip(FIRST_IP);
    mock.stub(
        json!({ "method": "PATCH", "urlPathPattern": format!("{RECORDS_PATH}/.+") }),
        200,
        r#"{"success": true, "errors": [], "messages": [], "result": {}}"#,
    );
    mock.stub_record(HOME, "1.1.1.1");
    mock.stub_record(NAS, FIRST_IP);

    await_log(&elephlink, "Running now", SOON);
    await_log(&elephlink, &format!("Current external IP address is {FIRST_IP}"), SOON);
    assert!(mock.count(json!({ "urlPath": "/down" })) >= 1, "the first IP service was not asked");

    await_log(&elephlink, &format!("Successfully updated Cloudflare record '{HOME}' to use ip {FIRST_IP}"), SOON);
    assert_eq!(mock.updates(HOME, FIRST_IP), 1);
    assert_eq!(mock.count(json!({ "method": "PATCH", "urlPath": format!("{RECORDS_PATH}/{NAS}") })), 0);

    mock.stub_record(HOME, FIRST_IP);
    mock.stub_ip(SECOND_IP);
    await_log(
        &elephlink,
        &format!("Successfully updated Cloudflare record '{NAS}' to use ip {SECOND_IP}"),
        NEXT_SCHEDULED_RUN,
    );
    assert_eq!(mock.updates(HOME, SECOND_IP), 1);
    assert_eq!(mock.updates(NAS, SECOND_IP), 1);

    let logs = logs(&elephlink);
    let logged: jiff::civil::DateTime = logs[..19].parse().unwrap();
    let age = jiff::ZonedDateTime::now().duration_since(&logged.in_tz("Pacific/Kiritimati").unwrap());
    assert!(age.abs() < jiff::SignedDuration::from_mins(5), "not in the configured time zone: {logs}");

    let asked = Instant::now();
    elephlink.stop_with_timeout(Some(10)).unwrap();
    assert!(asked.elapsed() < Duration::from_secs(5), "took {:?} to stop", asked.elapsed());
    assert_eq!(elephlink.exit_code().unwrap(), Some(143));
}

#[test]
#[ignore = "needs Docker and the ElephLink image"]
fn refuses_to_start_without_configuration() {
    assert_refuses_to_start(image().into(), &["Invalid configuration", "ELEPHLINK_DNS_RECORDS"]);
}

#[test]
#[ignore = "needs Docker and the ElephLink image"]
fn refuses_to_start_with_a_rejected_token() {
    let mock = Mock::start("token");
    mock.stub_list(401, r#"{"success": false, "errors": [{"code": 10000, "message": "Authentication error"}]}"#);

    let logs = assert_refuses_to_start(
        mock.elephlink().with_env_var("ELEPHLINK_LOG_LEVEL", "TRACE"),
        &["Authentication error", "Check the API token and the zone identifier"],
    );

    assert!(!logs.contains(TOKEN), "the token was logged:\n{logs}");
}

#[test]
#[ignore = "needs Docker and the ElephLink image"]
fn refuses_to_start_when_a_record_is_missing() {
    let mock = Mock::start("missing");
    mock.stub_record(HOME, FIRST_IP);
    mock.stub_records(NAS, json!([]));

    assert_refuses_to_start(mock.elephlink(), &["Record 'nas.example.com' does not exist"]);
}

#[test]
#[ignore = "needs Docker and the ElephLink image"]
fn refuses_an_untrusted_certificate() {
    let mock = Mock::start("untrusted");
    mock.stub_record(HOME, FIRST_IP);
    mock.stub_record(NAS, FIRST_IP);

    let elephlink = mock.untrusting().start().unwrap();

    await_log(&elephlink, "invalid peer certificate", SOON);
    assert_eq!(mock.count(json!({ "urlPathPattern": ".*" })), 0);
}
