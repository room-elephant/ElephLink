# Contributing

Pull requests are welcome! For major changes, please open an issue first to discuss what you would like to change.

## Build from source

You need [Rust](https://rustup.rs).

```bash
git clone https://github.com/Room-Elephant/ElephLink.git
cd ElephLink
cargo test
```

`rust-toolchain.toml` sets the Rust version, and `rustup` installs it on the first run. The `Dockerfile` must use the
same version.

Pull requests also check the formatting, the lints, and that the unit tests cover more than 80% of the lines in each file
except `main.rs`. The coverage check needs [cargo-llvm-cov](https://github.com/taiki-e/cargo-llvm-cov):

```bash
cargo fmt --check
cargo clippy --all-targets -- -D warnings
cargo llvm-cov --fail-under-file-lines 80 --ignore-filename-regex 'src/main\.rs'
```

## How the code is organised

- `src/domain`: what ElephLink does, and the two traits it needs from outside: `DnsProvider` and `IpSource`. It knows
  nothing about HTTP or Cloudflare.
- `src/adapters`: the implementations of those traits.
- `src/app`: configuration, schedule, logs and signals.
- `src/main.rs`: puts the pieces together.

To add a DNS provider, implement `DnsProvider` in a new file in `src/adapters`, add it to `DnsProviderConfig` in
`src/adapters/mod.rs`, and read its settings in `src/app/config.rs`.

## Build the Docker image

The image compiles the application itself, so it does not need a local build first.

```bash
docker build -t elephlink .
```

Run it with the environment variables described in the [README](README.md).

## Run the component tests

The component tests start the Docker image next to a fake Cloudflare and need Docker. A plain `cargo test` skips them.

```bash
docker build -t elephlink .
cargo test --test component -- --ignored
```

Set `ELEPHLINK_IMAGE` to test another image, such as `roomelephant/elephlink:latest`.
