#!/usr/bin/env bash
# After the release of a tag, moves development to the next whole version: the
# project becomes <next>-SNAPSHOT and the API is compared with the release.
set -euo pipefail

readonly tag=${1:?usage: start-next-version.sh <released tag>}
readonly tag_pattern='^v[0-9]+$'

if [[ ! $tag =~ $tag_pattern ]]; then
  echo "Tag '$tag' is not a whole-number version such as v1." >&2
  exit 1
fi

readonly released=${tag#v}
readonly next="$((released + 1))-SNAPSHOT"

# Replaces the version on the line after the first matching artifact only.
set_project_version() {
  local pom=$1 artifact=$2 version=$3
  awk -v artifact="<artifactId>$artifact</artifactId>" -v version="$version" '
    replace { sub(/<version>[^<]*<\/version>/, "<version>" version "</version>"); replace = 0 }
    index($0, artifact) && !done { replace = 1; done = 1 }
    { print }
  ' "$pom" > "$pom.next"
  mv "$pom.next" "$pom"
}

set_project_version pom.xml result "$next"
set_project_version benchmarks/pom.xml result-benchmarks "$next"
sed -i -E "s#<api.baseline>[^<]*</api.baseline>#<api.baseline>$released</api.baseline>#" pom.xml
sed -i -E "s#<api.breakOnChange>[^<]*</api.breakOnChange>#<api.breakOnChange>true</api.breakOnChange>#" pom.xml
sed -i -E "s#<result.version>[^<]*</result.version>#<result.version>$next</result.version>#" benchmarks/pom.xml

for pom in pom.xml benchmarks/pom.xml; do
  artifact=result
  [[ $pom == benchmarks/pom.xml ]] && artifact=result-benchmarks
  actual=$(bash scripts/project-version.sh "$pom" "$artifact")
  if [[ $actual != "$next" ]]; then
    echo "$pom holds '$actual' instead of $next." >&2
    exit 1
  fi
done

echo "Development moved to $next; the API is compared with $released."
