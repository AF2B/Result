#!/usr/bin/env bash
# Runs the Maven wrapper once, which downloads the Maven it pins when no run has done
# so yet. Maven Central sometimes refuses or drops that download on a CI runner: a
# download that fails is tried again, after a longer wait each time: the outages last
# a minute or two, so the attempts span more than three minutes.
set -euo pipefail

readonly attempts=5
readonly retry_delay_seconds=20

for attempt in $(seq "$attempts"); do
  if ./mvnw --batch-mode --no-transfer-progress --version > /dev/null; then
    exit 0
  fi
  if (( attempt == attempts )); then
    echo "The Maven wrapper could not download Maven in $attempts attempts." >&2
    exit 1
  fi
  sleep $(( attempt * retry_delay_seconds ))
done
