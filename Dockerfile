FROM maven:3-eclipse-temurin-25-alpine AS build

WORKDIR /build

COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q package -DskipTests -Dcheckstyle.skip -Djacoco.skip=true

RUN jlink \
    --add-modules java.base,java.logging,java.net.http \
    --strip-debug \
    --no-man-pages \
    --no-header-files \
    --compress=zip-6 \
    --output /runtime

FROM alpine:3

RUN addgroup -S elephlinkGroup \
    && adduser -S -G elephlinkGroup elephlinkUser

ENV JAVA_HOME=/opt/java
ENV PATH="${JAVA_HOME}/bin:${PATH}"

COPY --from=build /runtime ${JAVA_HOME}

WORKDIR /app

COPY --from=build /build/target/elephlink-jar-with-dependencies.jar elephlink/app.jar
COPY --chmod=755 entrypoint.sh entrypoint.sh

USER elephlinkUser
CMD ["./entrypoint.sh"]
