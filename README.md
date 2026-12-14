# ElephLink

[![‎ ](https://img.shields.io/badge/%E2%80%8E-room--elephant/ElephLink-green?style=flat&logo=github&link=https://github.com/Room-Elephant/ElephLink)](https://github.com/Room-Elephant/ElephLink) [![‎ ](https://img.shields.io/badge/%E2%80%8E-roomelephant/elephlink-green?style=flat&logo=docker&link=https://hub.docker.com/r/roomelephant/elephlink)](https://hub.docker.com/r/roomelephant/elephlink)

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Room-Elephant_ElephLink&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Room-Elephant_ElephLink) [![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Room-Elephant_ElephLink&metric=bugs)](https://sonarcloud.io/summary/new_code?id=Room-Elephant_ElephLink) [![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=Room-Elephant_ElephLink&metric=code_smells)](https://sonarcloud.io/summary/new_code?id=Room-Elephant_ElephLink) [![Duplicated Lines (%)](https://sonarcloud.io/api/project_badges/measure?project=Room-Elephant_ElephLink&metric=duplicated_lines_density)](https://sonarcloud.io/summary/new_code?id=Room-Elephant_ElephLink)

**ElephLink** is a powerful, lightweight Dynamic DNS (DDNS) client that uses the Cloudflare API to keep your domain name pointing
to your home network.

It allows you to reliably access self-hosted services (like a NAS, media server, or smart home hub) via a custom domain, even when
your Internet Service Provider assigns you a dynamic IP address.

## 🔥 Why Elephlink?

- **Cost-Effective**: No need to pay your ISP for a static IP address.
- **Effortless**: Runs on a schedule to automatically detect IP changes and update your DNS records in seconds.
- **Flexible**: Supports multiple domains, configurable IP detection services and cron-based scheduling.
- **Secure**: Works with modern Cloudflare API tokens for granular, secure access.
- **Footprint**: Low footprint on your system.

## 🚀 Features

- Seamless integration with the Cloudflare v4 API.
- Supports multiple DNS records across different domains.
- Periodic IP checking with cron-based scheduling.
- Pluggable IP detection services using a configurable list of providers.
- All configuration is done through environment variables, making it perfect for containerized deployments.

## ⚙️ How it Works

1. **IP Detection**: Regularly checks your public IP using one or more external services (at your choice).
2. **Cloudflare Validation**: Authenticates with Cloudflare and verifies your DNS records.
3. **DNS Update**: If your public IP changes, automatically updates the specified Cloudflare DNS records.
4. **Scheduling**: Runs on a user-defined schedule (e.g. every few minutes) using cron expressions.

## 🏃 Getting Started

### Prerequisites

- A Cloudflare account: https://dash.cloudflare.com/sign-up
- A registered domain name managed by Cloudflare.
- An `A` record (IPv4 only, see [Scope](#scope)) created in your Cloudflare DNS dashboard that you want to keep updated. The initial IP can be a placeholder like `1.1.1.1`.
- A Cloudflare API Token: https://dash.cloudflare.com/profile/api-tokens

| Type | Name       | Content | Proxy status | TTL  | 
|------|------------|---------|--------------|------|
| A    | domain.com | 1.1.1.1 | Proxied      | Auto |

### Running on Docker

```bash
docker run \
  --name elephlink \
  --restart unless-stopped \
  -e ELEPHLINK_CLOUDFLARE_EMAIL=user@example.com \
  -e ELEPHLINK_CLOUDFLARE_KEY=YOUR_CLOUDFLARE_API_TOKEN \
  -e ELEPHLINK_CLOUDFLARE_ZONE_ID=YOUR_ZONE_ID \
  -e ELEPHLINK_DNS_RECORDS=subdomain.yourdomain.com,another.yourdomain.com \
  -e JAVA_OPTS=-Xmx15m \
  roomelephant/elephlink:latest
```

or with Docker Compose:

```yml
services:
  elephlink:
    image: roomelephant/elephlink:latest
    restart: unless-stopped
    environment:
      ELEPHLINK_CLOUDFLARE_EMAIL: user@example.com
      ELEPHLINK_CLOUDFLARE_KEY: YOUR_CLOUDFLARE_API_TOKEN
      ELEPHLINK_CLOUDFLARE_ZONE_ID: YOUR_ZONE_ID
      ELEPHLINK_DNS_RECORDS: subdomain.yourdomain.com,another.yourdomain.com
      JAVA_OPTS: -Xmx15m
```

The application validates your configuration, verifies the DNS records in Cloudflare and starts the update schedule.

### Configuration

ElephLink is configured only with environment variables.

| Environment variable                 | Required | Default                                                                    | Description                                                                                                                                                                 |
|--------------------------------------|----------|----------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `ELEPHLINK_CLOUDFLARE_EMAIL`         | yes      |                                                                            | The email associated with your Cloudflare account.                                                                                                                          |
| `ELEPHLINK_CLOUDFLARE_KEY`           | yes      |                                                                            | Your Cloudflare API token or Global API key.                                                                                                                                |
| `ELEPHLINK_CLOUDFLARE_ZONE_ID`       | yes      |                                                                            | The Zone ID of your domain, found on the "Overview" page in the Cloudflare dashboard.                                                                                       |
| `ELEPHLINK_DNS_RECORDS`              | yes      |                                                                            | Comma-separated DNS records to keep updated.                                                                                                                                |
| `ELEPHLINK_CRON_EXPRESSION`          | no       | `*/5 * * * *`                                                              | UNIX cron expression for the update schedule. The default runs every 5 minutes. |
| `ELEPHLINK_DNS_TIMEOUT_SECONDS`      | no       | `1`                                                                        | Timeout for requesting and updating DNS records.                                                                                                                            |
| `ELEPHLINK_REFRESH_INTERVAL_SECONDS` | no       | `3600`                                                                     | How often to re-check the records in Cloudflare when the external IP has not changed. This corrects changes made in the dashboard. Records are always checked when the IP changes. |
| `ELEPHLINK_IP_SERVICES`              | no       | `https://api.ipify.org,https://ipv4.icanhazip.com,https://ipinfo.io/ip`   | Comma-separated web services that return your public IP address as plain text. ElephLink tries them in order until one succeeds.                                          |
| `ELEPHLINK_IP_TIMEOUT_SECONDS`       | no       | `1`                                                                        | Timeout for requesting the external IP.                                                                                                                                     |

A quick guide to cron expressions:

```
 ┌───────────── minute (0 - 59)
 │ ┌───────────── hour (0 - 23)
 │ │ ┌───────────── day of month (1 - 31)
 │ │ │ ┌───────────── month (1 - 12 or JAN-DEC)
 │ │ │ │ ┌───────────── day of week (0 - 6 or SUN-SAT, 0 = Sunday)
 │ │ │ │ │
 │ │ │ │ │
 * * * * *
```

#### Secrets

Values set in environment variables are visible to anyone who can inspect the container. To keep a value such as the
API key out of them, add `_FILE` to the variable's name and give the path of a file that holds the value, such as a
[Docker secret](https://docs.docker.com/compose/how-tos/use-secrets/):

```yml
services:
  elephlink:
    image: roomelephant/elephlink:latest
    environment:
      ELEPHLINK_CLOUDFLARE_EMAIL: user@example.com
      ELEPHLINK_CLOUDFLARE_KEY_FILE: /run/secrets/cloudflare_key
      ELEPHLINK_CLOUDFLARE_ZONE_ID: YOUR_ZONE_ID
      ELEPHLINK_DNS_RECORDS: subdomain.yourdomain.com
    secrets:
      - cloudflare_key

secrets:
  cloudflare_key:
    file: ./cloudflare_key.txt
```

### Running Java

1. **Download jar**

Download jar from the release notes: https://github.com/Room-Elephant/ElephLink/releases

```bash
wget https://github.com/Room-Elephant/ElephLink/releases/download/v1.0.1/elephlink-1.0.1.jar
```

2. **Run the Application**

Requires Java 25 or higher. Set the [environment variables](#configuration), then run:

```bash
java -jar elephlink-1.0.1.jar
```

### Build locally

1. **Build from Source**

```bash
git clone https://github.com/Room-Elephant/ElephLink.git
cd ElephLink
mvn clean install
```

2. **Run java application**

Use IntelliJ configuration [.run/Main.run.xml](.run/Main.run.xml) to run locally, adding the
[environment variables](#configuration) to it. Or use the commands provided above.

3. **Build the Docker image**

```bash
docker build -t elephlink .
```

4. **Run the container** with the [environment variables](#configuration), as in [Running on Docker](#running-on-docker).

### Scope

ElephLink only updates IPv4 addresses in `A` records.

- `AAAA` (IPv6) records are not supported. They are left untouched.
- Each name must have exactly one `A` record. A name with several `A` records is refused at startup.
- An IP service answer that is not an IPv4 address is ignored, and the next service is tried. Services that answer over IPv6
  when your host has IPv6 connectivity (such as `icanhazip.com`) can return an IPv6 address, so prefer IPv4-only services like
  `api.ipify.org`.

### Troubleshooting

You can use `-Dlog.level=DEBUG` to activate debugging logs. On docker, you can use the env variable `JAVA_OPTS` to pass the logging level.

## 🤝 Contributing

Pull requests are welcome! For major changes, please open an issue first to discuss what you would like to change.

## 🙇‍♂️ Acknowledgments

This project was inspired by the functionality of
the [K0p1-Git/cloudflare-ddns-updater](https://github.com/K0p1-Git/cloudflare-ddns-updater) bash script.

## License

This project is licensed under the MIT License. See the LICENSE file for details.
