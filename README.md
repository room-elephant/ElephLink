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
- All configuration is external, through YAML files or environment variables, making it perfect for containerized deployments.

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

1. **Running in Docker**

```bash
docker run \
  --name elephlink \
  --restart unless-stopped \
  -v /path/to/config/dir/:/config \
  -e JAVA_OPTS=-Xmx15m \
  roomelephant/elephlink:latest
```

or

```yml
services:
  elephlink:
    image: roomelephant/elephlink:latest
    volumes:
      - /path/to/config/dir/cloudflare.yml:/config/cloudflare.yml
      - /path/to/config/dir/ip-services.yml:/config/ip-services.yml
      - /path/to/config/dir/dns-records.yml:/config/dns-records.yml
```

or, without any configuration files, using [environment variables](#environment-variables):

```bash
docker run \
  --name elephlink \
  --restart unless-stopped \
  -e ELEPHLINK_CLOUDFLARE_EMAIL=user@example.com \
  -e ELEPHLINK_CLOUDFLARE_KEY=YOUR_CLOUDFLARE_API_TOKEN \
  -e ELEPHLINK_CLOUDFLARE_ZONE_ID=YOUR_ZONE_ID \
  -e ELEPHLINK_DNS_RECORDS=subdomain.yourdomain.com,another.yourdomain.com \
  -e ELEPHLINK_CRON_EXPRESSION="*/5 * * * *" \
  roomelephant/elephlink:latest
```

2. **Configuration**

The application will validate your configuration, verify the DNS records in Cloudflare and start the update schedule.

Create three YAML configuration files. You can start by copying the examples from `src/main/resources/`.

[cloudflare.yml](https://github.com/Room-Elephant/ElephLink/blob/main/src/main/resources/cloudflare.yml): This file handles your Cloudflare API credentials.

```yml
# The email associated with your Cloudflare account.
email: user@example.com
# Your Cloudflare API token or Global API key.
key: YOUR_CLOUDFLARE_API_TOKEN
# The Zone Identifier for your domain, found on the "Overview" page in the Cloudflare dashboard.
zoneIdentifier: YOUR_ZONE_ID
```

[dns-records.yml](https://github.com/Room-Elephant/ElephLink/blob/main/src/main/resources/dns-records.yml): This file defines which DNS records to update and how often.

```yml
# A list of DNS records you want ElephLink to manage.
records:
  - subdomain.yourdomain.com
  - another.yourdomain.com
# UNIX Cron Expression for the update schedule.
# This example runs every day at 04:00 AM
cron-expression: "0 4 * * *"
# Timeout for requesting and updating dns records
timeout-in-seconds: 3 # default 1 second
# How often to re-check the records in Cloudflare when the external IP has not changed.
# This corrects changes made in the Cloudflare dashboard. Records are always checked when the IP changes.
refresh-interval-in-seconds: 3600 # default 3600 seconds (1 hour)
```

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

[ip-services.yml](https://github.com/Room-Elephant/ElephLink/blob/main/src/main/resources/ip-services.yml): A list of web services that return your public IP address as plain text. ElephLink will try them in order until one succeeds.

```yml
# A list of plaintext IP reflector services.
services:
  - https://api.ipify.org
  - https://icanhazip.com
  - https://ipinfo.io/ip
# Timeout for requesting external ip
timeout-in-seconds: 1 # default 1 second
```

#### Environment variables

Every setting can also be set with an environment variable. An environment variable takes precedence over the same
setting in a file, so you can use files, environment variables or a mix of both. When every setting a file would hold is
set through the environment (or has a default), the file is not needed.

| Environment variable                 | File               | Setting                       |
|--------------------------------------|--------------------|-------------------------------|
| `ELEPHLINK_CLOUDFLARE_EMAIL`         | `cloudflare.yml`   | `email`                       |
| `ELEPHLINK_CLOUDFLARE_KEY`           | `cloudflare.yml`   | `key`                         |
| `ELEPHLINK_CLOUDFLARE_ZONE_ID`       | `cloudflare.yml`   | `zoneIdentifier`              |
| `ELEPHLINK_DNS_RECORDS`              | `dns-records.yml`  | `records` (comma-separated)   |
| `ELEPHLINK_CRON_EXPRESSION`          | `dns-records.yml`  | `cron-expression`             |
| `ELEPHLINK_DNS_TIMEOUT_SECONDS`      | `dns-records.yml`  | `timeout-in-seconds`          |
| `ELEPHLINK_REFRESH_INTERVAL_SECONDS` | `dns-records.yml`  | `refresh-interval-in-seconds` |
| `ELEPHLINK_IP_SERVICES`              | `ip-services.yml`  | `services` (comma-separated)  |
| `ELEPHLINK_IP_TIMEOUT_SECONDS`       | `ip-services.yml`  | `timeout-in-seconds`          |

The Docker image already contains a default `ip-services.yml`, so you only need `ELEPHLINK_IP_SERVICES` to change the
list of services.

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
      ELEPHLINK_CRON_EXPRESSION: "*/5 * * * *"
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

Requires Java 25 or higher.

```bash
java -jar elephlink-1.0.1.jar \
   --cloudflare-file=path/to/cloudflare.yaml \
   --dns-records-file=path/to/dns-records.yaml \
   --ip-service-file=path/to/ip-services.yaml
```

If your configuration files are in the same directory as the JAR, or you configure everything with
[environment variables](#environment-variables), you can omit the arguments:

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

Use IntelliJ configuration [.run/Main.run.xml](.run/Main.run.xml) to run locally.
Or use the configuration provided above.

2. **Build the Docker image**

```bash
docker build -t elephlink .
```

3. **Run the container**
   Place your configuration files (cloudflare.yaml, dns-records.yaml, ip-services.yaml) in a single directory (e.g., ./config). Then, run the
   container with that directory mounted as a volume.

```bash
docker run --name elephlink \
  -v $(pwd)/src/main/resources:/config \
  --restart always \
  -e JAVA_OPTS=-Xmx15m -XX:+UseSerialGC \
  elephlink
```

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
