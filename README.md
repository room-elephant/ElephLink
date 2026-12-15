# ElephLink

[![Release](https://img.shields.io/github/v/release/Room-Elephant/ElephLink)](https://github.com/Room-Elephant/ElephLink/releases) [![Docker Pulls](https://img.shields.io/docker/pulls/roomelephant/elephlink?logo=docker)](https://hub.docker.com/r/roomelephant/elephlink) [![License](https://img.shields.io/github/license/Room-Elephant/ElephLink)](LICENSE) [![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Room-Elephant_ElephLink&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Room-Elephant_ElephLink)

**Keep your Cloudflare DNS pointing at home, even when your ISP changes your IP.**

ElephLink is a small Dynamic DNS (DDNS) client for Cloudflare. It watches your public IP address and updates your DNS
records the moment it changes, so your NAS, media server or smart home hub stays reachable at your own domain without
paying for a static IP.

## 🔥 Why ElephLink?

- **Self-healing**: Besides following IP changes, it re-checks your records every hour and puts back the right IP if
  someone changed them in the Cloudflare dashboard.
- **Failover IP detection**: Asks a list of IP services in order and moves to the next one when a service is down,
  slow or returns something that is not an IPv4 address.
- **Fails fast, recovers patiently**: A bad token or a missing record stops it at startup with a clear message. If
  Cloudflare is just unreachable, for example when the host boots before the network, it keeps retrying.
- **Secure by default**: Uses scoped Cloudflare API tokens, reads secrets from files (Docker and Compose secrets) and
  runs as a non-root user.
- **Tiny**: A native binary that needs no Java runtime and uses about 8 MB of memory. Images for `amd64` and `arm64`,
  so it runs on a Raspberry Pi or a NAS.
- **Simple to run**: One container, configured with environment variables, on a cron schedule you choose.

ElephLink updates IPv4 `A` records only. See [Scope](#scope).

## 🏃 Quick start

### Prerequisites

1. A domain managed by [Cloudflare](https://dash.cloudflare.com/sign-up).
2. An `A` record for each name you want to keep updated. The initial IP can be a placeholder:

   | Type | Name       | Content | Proxy status | TTL  |
   |------|------------|---------|--------------|------|
   | A    | domain.com | 1.1.1.1 | Proxied      | Auto |

3. A [Cloudflare API token](https://dash.cloudflare.com/profile/api-tokens) with the `Zone.DNS: Edit` permission.
4. Your Zone ID, found on the domain's "Overview" page in the Cloudflare dashboard.
5. Docker 20.10.10 or newer.

### Run it

The image is published to Docker Hub as `roomelephant/elephlink` and to the GitHub Container Registry as
`ghcr.io/room-elephant/elephlink`.

```bash
docker run -d \
  --name elephlink \
  --restart unless-stopped \
  -e ELEPHLINK_CLOUDFLARE_KEY=YOUR_CLOUDFLARE_API_TOKEN \
  -e ELEPHLINK_CLOUDFLARE_ZONE_ID=YOUR_ZONE_ID \
  -e ELEPHLINK_DNS_RECORDS=subdomain.yourdomain.com,another.yourdomain.com \
  roomelephant/elephlink:latest
```

or with Docker Compose, keeping the token in a secret:

```yml
services:
  elephlink:
    image: roomelephant/elephlink:latest
    restart: unless-stopped
    environment:
      ELEPHLINK_CLOUDFLARE_KEY_FILE: /run/secrets/cloudflare_key
      ELEPHLINK_CLOUDFLARE_ZONE_ID: YOUR_ZONE_ID
      ELEPHLINK_DNS_RECORDS: subdomain.yourdomain.com,another.yourdomain.com
    secrets:
      - cloudflare_key

secrets:
  cloudflare_key:
    file: ./cloudflare_key.txt
```

ElephLink checks your configuration and records, updates them right away, then keeps running on the schedule. When it
works, the logs (`docker logs elephlink`) show:

```
Starting Elephlink ...
Running now, then on the schedule '*/5 * * * *'.
Current external IP address is 203.0.113.7.
Successfully updated cloudflare record 'subdomain.yourdomain.com' to use ip 203.0.113.7 instead of 1.1.1.1.
```

## ⚙️ Configuration

ElephLink is configured with environment variables.

| Environment variable                 | Required | Default                                                                   | Description                                                                                                                       |
|--------------------------------------|----------|---------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------|
| `ELEPHLINK_CLOUDFLARE_KEY`           | yes      |                                                                           | A Cloudflare API token with the `Zone.DNS: Edit` permission for the zone. Global API keys are not supported.                      |
| `ELEPHLINK_CLOUDFLARE_ZONE_ID`       | yes      |                                                                           | The Zone ID of your domain.                                                                                                       |
| `ELEPHLINK_DNS_RECORDS`              | yes      |                                                                           | Comma-separated DNS records to keep updated. They must all belong to the zone.                                                   |
| `ELEPHLINK_CRON_EXPRESSION`          | no       | `*/5 * * * *`                                                             | UNIX cron expression for the update schedule. The default runs every 5 minutes.                                                  |
| `ELEPHLINK_DNS_TIMEOUT_SECONDS`      | no       | `5`                                                                       | Timeout for requesting and updating DNS records.                                                                                  |
| `ELEPHLINK_REFRESH_INTERVAL_SECONDS` | no       | `3600`                                                                    | How often to re-check the records in Cloudflare when the IP has not changed. Records are always checked when the IP changes.     |
| `ELEPHLINK_IP_SERVICES`              | no       | `https://api.ipify.org, https://ipv4.icanhazip.com, https://ipinfo.io/ip` | Comma-separated web services that return your public IP address as plain text, tried in order until one succeeds.                |
| `ELEPHLINK_IP_TIMEOUT_SECONDS`       | no       | `5`                                                                       | Timeout for requesting the external IP.                                                                                           |

Any variable can also be read from a file by adding `_FILE` to its name, e.g.
`ELEPHLINK_CLOUDFLARE_KEY_FILE=/run/secrets/cloudflare_key`.

A quick guide to cron expressions:

```
 ┌───────────── minute (0 - 59)
 │ ┌───────────── hour (0 - 23)
 │ │ ┌───────────── day of month (1 - 31)
 │ │ │ ┌───────────── month (1 - 12 or JAN-DEC)
 │ │ │ │ ┌───────────── day of week (0 - 6 or SUN-SAT, 0 = Sunday)
 │ │ │ │ │
 * * * * *
```

## Scope

ElephLink only updates IPv4 addresses in `A` records, in one Cloudflare zone.

- `AAAA` (IPv6) records are not supported. They are left untouched.
- Each name must have exactly one `A` record. A name with several `A` records is refused at startup.
- An IP service answer that is not an IPv4 address is ignored, and the next service is tried. Services that answer over
  IPv6 when your host has IPv6 connectivity can return an IPv6 address, so prefer IPv4-only services like
  `api.ipify.org`.

## Troubleshooting

To see debug logs, set the log level through `JAVA_OPTS`:

```bash
docker run ... -e JAVA_OPTS=-Dlog.level=DEBUG roomelephant/elephlink:latest
```

ElephLink is a native binary, so `JAVA_OPTS` accepts `-D` settings and `-Xmx`, but not JVM flags such as
`-XX:+UseSerialGC`. If ElephLink stops with `Could not find option`, remove the `-XX:` flags from `JAVA_OPTS`.

If ElephLink stops with `Failed to create the main Isolate`, check your Docker version. Versions older than 20.10.10
block a system call that ElephLink needs to start.

## 🤝 Contributing

Pull requests are welcome! For major changes, please open an issue first to discuss what you would like to change. See
[CONTRIBUTING.md](CONTRIBUTING.md) to build ElephLink from source.

## 🙇 Acknowledgments

This project was inspired by the [K0p1-Git/cloudflare-ddns-updater](https://github.com/K0p1-Git/cloudflare-ddns-updater)
bash script.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.
