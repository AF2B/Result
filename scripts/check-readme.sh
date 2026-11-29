#!/usr/bin/env bash
# Compiles the Java examples of README.md against the built library, so the
# documentation cannot drift from the API. Run after the library is built.
set -euo pipefail

readonly readme="README.md"
readonly classes="target/classes"
readonly work="target/readme-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly classpath_file="$work/classpath.txt"

if [[ ! -d $classes ]]; then
  echo "Build the library first: $classes is missing." >&2
  exit 1
fi

mkdir -p "$work/classes"

# The optional dependencies too, so the JSON example compiles.
./mvnw --batch-mode --quiet --no-transfer-progress dependency:build-classpath \
  -Dmdep.outputFile="$classpath_file" -Dmdep.includeScope=compile

examples=$(awk '/^```java$/ { inside = 1; next } /^```$/ { inside = 0 } inside' "$readme")
if [[ -z $examples ]]; then
  echo "$readme has no Java examples." >&2
  exit 1
fi

{
  echo "import com.fasterxml.jackson.core.JsonProcessingException;"
  echo "import com.fasterxml.jackson.core.type.TypeReference;"
  echo "import com.fasterxml.jackson.databind.ObjectMapper;"
  echo "import io.github.af2b.result.NonEmptyList;"
  echo "import io.github.af2b.result.Result;"
  echo "import io.github.af2b.result.jackson.ResultModule;"
  echo "import java.io.IOException;"
  echo "import java.nio.file.Files;"
  echo "import java.nio.file.Path;"
  echo "import java.util.List;"
  echo "import java.util.concurrent.CompletionStage;"
  echo
  echo "final class ReadmeExamples {"
  printf '%s\n' "$examples"
  echo "}"
} > "$work/ReadmeExamples.java"

"$javac" -Xlint:all -Werror --release 21 \
  -cp "$classes:$(cat "$classpath_file")" -d "$work/classes" "$work/ReadmeExamples.java"

echo "The examples of $readme compile."
