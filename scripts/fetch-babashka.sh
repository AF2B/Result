#!/usr/bin/env bash
# Downloads the Babashka that builds the site into target/bin, and fails unless it is
# the exact file that was pinned.
set -euo pipefail

readonly version=1.13.225
readonly sha256=ab0e98307405ba19e7c5ba0c3c7cd17a6f90aa90577a72709055f120796d6bfe
readonly archive="babashka-$version-linux-amd64-static.tar.gz"
readonly url="https://github.com/babashka/babashka/releases/download/v$version/$archive"
readonly attempts=3
readonly retry_delay_seconds=5

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

curl --fail --silent --show-error --location \
  --retry "$attempts" --retry-delay "$retry_delay_seconds" --retry-all-errors \
  --output "$work/$archive" "$url"
echo "$sha256  $work/$archive" | sha256sum --check --quiet
mkdir -p target/bin
tar -xzf "$work/$archive" -C target/bin bb
target/bin/bb --version
