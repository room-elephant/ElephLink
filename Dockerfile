FROM maven:3-eclipse-temurin-27-alpine AS build

WORKDIR /build

COPY pom.xml .
COPY src src
ARG VERSION
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q package -DskipTests -Dcheckstyle.skip -Djacoco.skip=true ${VERSION:+-Drevision=$VERSION}

FROM ghcr.io/graalvm/native-image-community:25.0.2 AS graalvm

FROM debian:trixie-slim AS native

RUN apt-get update \
    && apt-get install -y --no-install-recommends gcc libc6-dev zlib1g-dev \
    && rm -rf /var/lib/apt/lists/*

COPY --from=graalvm /usr/lib64/graalvm/graalvm-community-java25 /opt/graalvm

WORKDIR /native

COPY --from=build /build/target/elephlink-jar-with-dependencies.jar app.jar
RUN /opt/graalvm/bin/native-image --static-nolibc -march=compatibility --no-fallback -jar app.jar -o elephlink \
    && ! readelf -n elephlink | grep -E 'x86-64-v[234]'

FROM busybox:glibc

RUN addgroup -S elephlinkGroup \
    && adduser -S -G elephlinkGroup elephlinkUser

WORKDIR /app

COPY --from=native /native/elephlink elephlink/elephlink
COPY --chmod=755 entrypoint.sh entrypoint.sh

USER elephlinkUser
CMD ["./entrypoint.sh"]
