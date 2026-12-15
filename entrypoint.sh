#!/bin/sh

if [ -n "${JAVA_OPTS}" ]; then
  echo "Using JAVA_OPTS: $JAVA_OPTS"
fi

exec /app/elephlink/elephlink -Xmx16m ${JAVA_OPTS}
