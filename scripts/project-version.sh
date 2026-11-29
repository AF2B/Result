#!/usr/bin/env bash
# Prints the version of the project in a pom.xml: the line after the first
# artifact identifier, which belongs to the project and not to a dependency.
set -euo pipefail

readonly pom=${1:-pom.xml}
readonly artifact=${2:-result}

awk -v artifact="<artifactId>$artifact</artifactId>" '
  index($0, artifact) && !found {
    found = 1
    getline
    if (match($0, /<version>[^<]*<\/version>/)) {
      print substr($0, RSTART + 9, RLENGTH - 19)
    }
    exit
  }
' "$pom"
