#!/usr/bin/env bash
# Compiles the Java examples of README.md against every module, so the
# documentation cannot drift from the API. Run after "make check", which writes
# the class path of each module.
set -euo pipefail

source scripts/modules.sh

readonly readme="README.md"
readonly work="target/readme-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"

classpath=""
for module in "${modules[@]}"; do
  if [[ ! -d $module/target/classes || ! -f $module/target/classpath.txt ]]; then
    echo "Run \"make check\" first: $module is not built." >&2
    exit 1
  fi
  classpath+="$module/target/classes:$(cat "$module/target/classpath.txt"):"
done

mkdir -p "$work/classes"

examples=$(awk '/^```java$/ { inside = 1; next } /^```$/ { inside = 0 } inside' "$readme")
if [[ -z $examples ]]; then
  echo "$readme has no Java examples." >&2
  exit 1
fi

{
  echo "import static io.github.af2b.result.assertj.ResultAssert.assertThat;"
  echo "import static org.assertj.core.api.Assertions.assertThat;"
  echo
  echo "import com.fasterxml.jackson.core.JsonProcessingException;"
  echo "import com.fasterxml.jackson.core.type.TypeReference;"
  echo "import com.fasterxml.jackson.databind.ObjectMapper;"
  echo "import io.github.af2b.result.NonEmptyList;"
  echo "import io.github.af2b.result.Result;"
  echo "import io.github.af2b.result.ResultStages;"
  echo "import io.github.af2b.result.jaxrs.Problem;"
  echo "import io.github.af2b.result.jackson.ResultModule;"
  echo "import io.github.af2b.result.spring.ResultResponseAdvice;"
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
  echo "import java.util.concurrent.CompletableFuture;"
  echo "import java.util.concurrent.CompletionStage;"
  echo "import java.util.concurrent.Executor;"
  echo "import net.jqwik.api.ForAll;"
  echo "import net.jqwik.api.Property;"
  echo "import org.springframework.context.annotation.Bean;"
  echo "import org.springframework.http.HttpStatus;"
  echo "import org.springframework.http.ProblemDetail;"
  echo "import org.springframework.web.bind.annotation.GetMapping;"
  echo "import org.springframework.web.bind.annotation.PathVariable;"
  echo "import org.springframework.web.bind.annotation.ResponseStatus;"
  echo "import org.springframework.web.bind.annotation.RestController;"
  echo "import tools.jackson.databind.json.JsonMapper;"
  echo
  echo "final class ReadmeExamples {"
  printf '%s\n' "$examples"
  echo "}"
} > "$work/ReadmeExamples.java"

"$javac" -Xlint:all -Werror --release 21 \
  -cp "${classpath%:}" -d "$work/classes" "$work/ReadmeExamples.java"

echo "The examples of $readme compile."
