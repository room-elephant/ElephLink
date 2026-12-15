FROM rust:1.100.1-alpine AS build

RUN apk add --no-cache musl-dev gcc make cmake

WORKDIR /build

COPY Cargo.toml Cargo.lock ./
COPY src src
ARG VERSION=dev
RUN --mount=type=cache,target=/usr/local/cargo/registry \
    ELEPHLINK_VERSION="$VERSION" cargo build --release --locked \
    && install -D target/release/elephlink /out/elephlink

FROM scratch

COPY --from=build /out/elephlink /elephlink

USER 100:101
ENTRYPOINT ["/elephlink"]
