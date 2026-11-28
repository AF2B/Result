#!/usr/bin/env bash
# Fails unless the tag is a whole-number version (v1, v2, ...), names the version
# in pom.xml, and that version is final.
set -euo pipefail

readonly tag=${1:?usage: check-release-version.sh <tag>}
readonly tag_pattern='^v[0-9]+$'

if [[ ! $tag =~ $tag_pattern ]]; then
  echo "Tag '$tag' is not a whole-number version such as v1." >&2
  exit 1
fi

# The version is the line right after the artifact identifier of the project.
version=$(sed -n '/<artifactId>result<\/artifactId>/{n;s:.*<version>\(.*\)</version>.*:\1:p;}' pom.xml)
readonly version

if [[ -z $version ]]; then
  echo "No project version found in pom.xml." >&2
  exit 1
fi

if [[ $version == *-SNAPSHOT ]]; then
  echo "pom.xml holds the snapshot $version: set a final version first." >&2
  exit 1
fi

if [[ $tag != "v$version" ]]; then
  echo "Tag '$tag' does not match the version $version in pom.xml." >&2
  exit 1
fi

echo "Releasing $version."
