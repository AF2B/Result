#!/usr/bin/env bash
# After the release of a tag, moves development to the next whole version: every
# module becomes <next>-SNAPSHOT, its API is compared with the release and the
# documentation installs the release.
set -euo pipefail

source scripts/modules.sh

readonly tag=${1:?usage: start-next-version.sh <released tag>}
readonly tag_pattern='^v[0-9]+$'

if [[ ! $tag =~ $tag_pattern ]]; then
  echo "Tag '$tag' is not a whole-number version such as v1." >&2
  exit 1
fi

readonly released=${tag#v}
readonly next="$((released + 1))-SNAPSHOT"

# Replaces the version on the line after the first matching artifact only: the
# project itself in the parent, the parent reference in a module.
set_version_after() {
  local pom=$1 artifact=$2 version=$3
  awk -v artifact="<artifactId>$artifact</artifactId>" -v version="$version" '
    replace { sub(/<version>[^<]*<\/version>/, "<version>" version "</version>"); replace = 0 }
    index($0, artifact) && !done { replace = 1; done = 1 }
    { print }
  ' "$pom" > "$pom.next"
  mv "$pom.next" "$pom"
}

require_version() {
  local pom=$1 artifact=$2
  local actual
  actual=$(bash scripts/project-version.sh "$pom" "$artifact")
  if [[ $actual != "$next" ]]; then
    echo "$pom holds '$actual' instead of $next." >&2
    exit 1
  fi
}

set_version_after pom.xml result-parent "$next"
require_version pom.xml result-parent
for module in "${modules[@]}"; do
  set_version_after "$module/pom.xml" result-parent "$next"
  require_version "$module/pom.xml" result-parent
done
set_version_after result-bom/pom.xml result-bom "$next"
require_version result-bom/pom.xml result-bom
set_version_after benchmarks/pom.xml result-benchmarks "$next"
require_version benchmarks/pom.xml result-benchmarks
set_version_after fuzz/pom.xml result-fuzz "$next"
require_version fuzz/pom.xml result-fuzz
set_version_after examples/pom.xml result-examples "$next"
require_version examples/pom.xml result-examples

sed -i -E "s#<api.baseline>[^<]*</api.baseline>#<api.baseline>$released</api.baseline>#" pom.xml
sed -i -E "s#<api.breakOnChange>[^<]*</api.breakOnChange>#<api.breakOnChange>true</api.breakOnChange>#" pom.xml
sed -i -E "s#<result.version>[^<]*</result.version>#<result.version>$next</result.version>#" \
  benchmarks/pom.xml fuzz/pom.xml examples/pom.xml

# The documentation installs the release.
sed -i -E "s#<version>[0-9]+</version>#<version>$released</version>#; \
  s#(io\.github\.af2b:result[a-z0-9-]*):[0-9]+\"#\1:$released\"#; \
  s#latest published version is [0-9]+#latest published version is $released#" README.md docs/*.md

echo "Development moved to $next; the API is compared with $released."
