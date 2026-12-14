#!/bin/bash

if [ -n "${JAVA_OPTS}" ]; then
  echo "Using JAVA_OPTS: $JAVA_OPTS"
fi

exec java -XX:+UseSerialGC -XX:+UseCompactObjectHeaders ${JAVA_OPTS} -jar /app/elephlink/app.jar
