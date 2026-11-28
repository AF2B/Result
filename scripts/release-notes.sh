#!/usr/bin/env bash
# Prints the section of CHANGELOG.md for one version, without its heading.
set -euo pipefail

readonly version=${1:?usage: release-notes.sh <version>}
readonly changelog="CHANGELOG.md"

notes=$(
  awk -v heading="## [$version]" '
    index($0, heading) == 1 { inside = 1; next }
    inside && /^## \[/ { exit }
    inside { print }
  ' "$changelog"
)

if [[ -z ${notes//[[:space:]]/} ]]; then
  echo "$changelog has no notes for $version." >&2
  exit 1
fi

printf '%s\n' "$notes"
