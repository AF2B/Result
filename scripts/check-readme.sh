#!/usr/bin/env bash
# Compiles the Java examples of README.md against the built library, so the
# documentation cannot drift from the API. Run after the library is built.
set -euo pipefail

readonly readme="README.md"
readonly classes="target/classes"
readonly work="target/readme-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"

if [[ ! -d $classes ]]; then
  echo "Build the library first: $classes is missing." >&2
  exit 1
fi

mkdir -p "$work/classes"

examples=$(awk '/^```java$/ { inside = 1; next } /^```$/ { inside = 0 } inside' "$readme")
if [[ -z $examples ]]; then
  echo "$readme has no Java examples." >&2
  exit 1
fi

{
  echo "import io.github.af2b.result.NonEmptyList;"
  echo "import io.github.af2b.result.Result;"
  echo "import java.util.List;"
  echo
  echo "final class ReadmeExamples {"
  printf '%s\n' "$examples"
  echo "}"
} > "$work/ReadmeExamples.java"

"$javac" -Xlint:all -Werror --release 21 \
  -cp "$classes" -d "$work/classes" "$work/ReadmeExamples.java"

echo "The examples of $readme compile."
