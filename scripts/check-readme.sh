#!/usr/bin/env bash
# Checks the examples of README.md and of the guides in docs/ against the current code, so
# the documentation cannot drift from it:
# - every ```java block compiles; the blocks of a document share one class;
# - a document with a main method runs, and prints its ```text output blocks;
# - a block marked from=<file> is a part of that file, whatever its indentation;
# - the installed version is the last release.
# A ```java ignore block is not checked. Run after "make check", which writes the class
# path of each module.
set -euo pipefail

source scripts/modules.sh

readonly documents=(README.md docs/*.md)
readonly work="target/readme-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly java="${JAVA_HOME:+$JAVA_HOME/bin/}java"

classpath=""
for module in "${modules[@]}"; do
  if [[ ! -d $module/target/classes || ! -f $module/target/classpath.txt ]]; then
    echo "Run \"make check\" first: $module is not built." >&2
    exit 1
  fi
  classpath+="$module/target/classes:$(cat "$module/target/classpath.txt"):"
done

mkdir -p "$work/classes"

# The imports every document may use; each document becomes one class.
imports() {
  echo "import static io.github.af2b.result.assertj.ResultAssert.assertThat;"
  echo "import static org.assertj.core.api.Assertions.assertThat;"
  echo
  echo "import com.fasterxml.jackson.core.JsonProcessingException;"
  echo "import com.fasterxml.jackson.core.type.TypeReference;"
  echo "import com.fasterxml.jackson.databind.ObjectMapper;"
  echo "import graphql.execution.DataFetcherResult;"
  echo "import graphql.schema.DataFetchingEnvironment;"
  echo "import io.github.af2b.result.ErrorContext;"
  echo "import io.github.af2b.result.NonEmptyList;"
  echo "import io.github.af2b.result.NonEmptySet;"
  echo "import io.github.af2b.result.Result;"
  echo "import io.github.af2b.result.ResultStages;"
  echo "import io.github.af2b.result.graphql.GraphQLResults;"
  echo "import io.github.af2b.result.grpc.GrpcResults;"
  echo "import io.github.af2b.result.jaxrs.Problem;"
  echo "import io.github.af2b.result.jackson.ResultModule;"
  echo "import io.github.af2b.result.micrometer.ResultMeter;"
  echo "import io.github.af2b.result.resilience4j.ResultRetries;"
  echo "import io.github.af2b.result.spring.ResultResponseAdvice;"
  echo "import io.github.af2b.result.spring.tx.ResultRollbackAdvisor;"
  echo "import io.github.resilience4j.retry.RetryConfig;"
  echo "import io.grpc.Status;"
  echo "import io.grpc.stub.StreamObserver;"
  echo "import io.micrometer.core.instrument.MeterRegistry;"
  echo "import io.github.af2b.result.validation.BeanValidation;"
  echo "import io.github.af2b.result.vavr.VavrResults;"
  echo "import io.vavr.control.Either;"
  echo "import io.vavr.control.Try;"
  echo "import jakarta.validation.Validator;"
  echo "import jakarta.ws.rs.core.Response;"
  echo "import jakarta.validation.constraints.Min;"
  echo "import jakarta.validation.constraints.NotBlank;"
  echo "import java.io.IOException;"
  echo "import java.nio.file.Files;"
  echo "import java.nio.file.Path;"
  echo "import java.util.List;"
  echo "import java.util.Map;"
  echo "import java.util.Optional;"
  echo "import java.util.concurrent.CompletableFuture;"
  echo "import java.util.concurrent.CompletionStage;"
  echo "import java.util.concurrent.Executor;"
  echo "import net.jqwik.api.ForAll;"
  echo "import net.jqwik.api.Property;"
  echo "import org.springframework.beans.factory.config.BeanDefinition;"
  echo "import org.springframework.context.annotation.Bean;"
  echo "import org.springframework.context.annotation.Role;"
  echo "import org.springframework.http.HttpStatus;"
  echo "import org.springframework.http.ProblemDetail;"
  echo "import org.springframework.transaction.interceptor.TransactionAttributeSource;"
  echo "import org.springframework.web.bind.annotation.GetMapping;"
  echo "import org.springframework.web.bind.annotation.PathVariable;"
  echo "import org.springframework.web.bind.annotation.ResponseStatus;"
  echo "import org.springframework.web.bind.annotation.RestController;"
  echo "import tools.jackson.databind.json.JsonMapper;"
}

# The text of the fenced blocks of a document that open with exactly the given line.
blocks() {
  awk -v fence="\`\`\`$2" '$0 == fence { inside = 1; next } /^```$/ { inside = 0 } inside' "$1"
}

# Lines joined by a separator no source has, without indentation or blank lines.
flatten() {
  sed -E 's/^[[:space:]]+//; s/[[:space:]]+$//; /^$/d' | tr '\n' '\001'
}

check_quotes() {
  local document=$1 found line source quote
  while IFS= read -r found; do
    line=${found%%:*}
    source=${found#*from=}
    if [[ ! -f $source ]]; then
      echo "$document:$line quotes $source, which does not exist." >&2
      exit 1
    fi
    quote=$(tail -n "+$((line + 1))" "$document" | sed '/^```$/,$d' | flatten)
    if [[ -z $quote || $(flatten < "$source") != *"$quote"* ]]; then
      echo "$document:$line quotes $source, which no longer has that text." >&2
      exit 1
    fi
  done < <(grep -nE '^```[a-z]+ from=' "$document" || true)
}

released=$(sed -nE 's#.*<api.baseline>(.*)</api.baseline>.*#\1#p' pom.xml)
readonly released

# The only version a document names is the one in its installation examples.
check_version() {
  local document=$1 version
  while IFS= read -r version; do
    if [[ $version != "$released" ]]; then
      echo "$document installs version $version; the last release is $released." >&2
      exit 1
    fi
  done < <(sed -nE 's#.*<version>([0-9]+)</version>.*#\1#p; s#.*io\.github\.af2b:result[a-z0-9-]*:([0-9]+)".*#\1#p' "$document")
}

sources=()
runnable=()
for document in "${documents[@]}"; do
  check_quotes "$document"
  check_version "$document"
  examples=$(blocks "$document" java)
  if [[ -z $examples ]]; then
    continue
  fi
  name=$(basename "$document" .md | tr -c '[:alnum:]\n' '_')
  class="Examples_${name}"
  {
    # A document shows the imports of its first example; here they go before the class, in
    # place of the shared import of a class with the same name.
    own=$(grep -E '^import ' <<< "$examples" || true)
    imports | while IFS= read -r line; do
      if [[ $line == "import static"* || $own != *".${line##*.}"* ]]; then
        printf '%s\n' "$line"
      fi
    done
    printf '%s\n' "$own"
    echo
    echo "final class $class {"
    grep -vE '^import ' <<< "$examples"
    echo "}"
  } > "$work/$class.java"
  sources+=("$work/$class.java")
  if grep -q 'static void main(' <<< "$examples"; then
    runnable+=("$document:$class")
  fi
done

if ((${#sources[@]} == 0)); then
  echo "No document has Java examples." >&2
  exit 1
fi

"$javac" -Xlint:all -Werror --release 21 \
  -cp "${classpath%:}" -d "$work/classes" "${sources[@]}"

for entry in "${runnable[@]}"; do
  document=${entry%:*}
  if ! diff -u --label "$document" --label "what it prints" \
    <(blocks "$document" "text output") \
    <("$java" -cp "$work/classes:${classpath%:}" "${entry##*:}" 2>&1); then
    echo "$document shows an output that its example does not print." >&2
    exit 1
  fi
done

echo "The examples of ${documents[*]} compile; ${#runnable[@]} of them run and print what they show."
