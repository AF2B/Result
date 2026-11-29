#!/usr/bin/env bash
# Builds every jar twice from clean and fails unless both builds are identical,
# byte for byte: anyone can rebuild a release and compare it with Maven Central.
set -euo pipefail

source scripts/modules.sh

readonly mvn="./mvnw --batch-mode --quiet --no-transfer-progress"
# Outside target, which the second build cleans.
work=$(mktemp -d)
readonly work
trap 'rm -r -- "$work"' EXIT

build() {
  $mvn -P release clean package -DskipTests -Dgpg.skip -Dcyclonedx.skip
}

checksums() {
  local jars=()
  for module in "${modules[@]}"; do
    jars+=("$module"/target/*.jar)
  done
  sha256sum "${jars[@]}"
}

build
checksums > "$work/first.sha256"

build
checksums > "$work/second.sha256"

if ! diff -u "$work/first.sha256" "$work/second.sha256"; then
  echo "Two builds of the same sources produced different jars." >&2
  exit 1
fi

echo "Two builds produced the same $(wc -l < "$work/first.sha256") jars."
