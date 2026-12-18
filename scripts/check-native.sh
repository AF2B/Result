#!/usr/bin/env bash
# Builds a GraalVM native image that writes and reads results with both JSON
# modules, drives the Resilience4j, gRPC and Micrometer modules and maps an
# annotated error with the Spring module, then runs it:
# the library holds no reflection a native image cannot see. Run after "make native" has packaged the modules and written their class
# paths; needs native-image on the PATH.
set -euo pipefail

readonly work="target/native-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly expected='{"ok":1} {"err":"x"} Ok[value=1] Err[error=x] Ok[value=2] 1.0 UNAVAILABLE loading: x Ok[value=[1]] {"M-001":["BASIC","DENTAL"]} true true true true true true {"ok":"INSTANCE"} Ok[value=INSTANCE] 404'
readonly modules=(result result-jackson result-jackson3 result-resilience4j result-grpc result-micrometer result-spring)

if ! command -v native-image > /dev/null; then
  echo "native-image is not on the PATH: install GraalVM first." >&2
  exit 1
fi

# The jar of a module, without its sources and Javadoc.
module_jar() {
  local module=$1 candidate
  for candidate in "$module"/target/"$module"-*.jar; do
    case $candidate in
      *-sources.jar | *-javadoc.jar) ;;
      *)
        echo "$candidate"
        return
        ;;
    esac
  done
  echo "Package $module first: no jar in $module/target." >&2
  exit 1
}

# The run-time dependencies of a module: neither the optional annotation jars nor
# the other modules, which come from their own target.
runtime_path() {
  local module=$1
  tr ':' '\n' < "$module/target/classpath.txt" \
    | { grep -v -e jspecify -e error_prone -e /target/ -e io/github/af2b || true; } | paste -sd:
}

classpath=""
for module in "${modules[@]}"; do
  classpath+="${classpath:+:}$(module_jar "$module")"
  dependencies=$(runtime_path "$module")
  classpath+="${dependencies:+:$dependencies}"
done
readonly classpath

mkdir -p "$work/src/demo" "$work/classes"

cat > "$work/src/demo/Main.java" <<'JAVA'
package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import io.github.af2b.result.ResultStages;
import io.github.af2b.result.grpc.GrpcResults;
import io.github.af2b.result.micrometer.ResultMeter;
import io.github.af2b.result.resilience4j.ResultRetries;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.grpc.Status;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import tools.jackson.databind.json.JsonMapper;

public final class Main {
  private Main() {}

  @org.springframework.web.bind.annotation.ResponseStatus(
      org.springframework.http.HttpStatus.NOT_FOUND)
  record MissingMember(String id) {}

  public static void main(String[] arguments) throws Exception {
    var notFound =
        io.github.af2b.result.spring.ProblemMapper.responseStatuses()
            .toProblem(Result.err(new MissingMember("M-001")).context("loading").errorOptional().orElseThrow());
    var jackson2 = new ObjectMapper().registerModule(new io.github.af2b.result.jackson.ResultModule());
    var jackson3 =
        JsonMapper.builder().addModule(new io.github.af2b.result.jackson3.ResultModule()).build();
    String written2 = jackson2.writeValueAsString(Result.ok(1));
    String written3 = jackson3.writeValueAsString(Result.err("x"));
    Result<Integer, String> read2 =
        jackson2.readValue(
            written2, new com.fasterxml.jackson.core.type.TypeReference<Result<Integer, String>>() {});
    Result<Integer, String> read3 =
        jackson3.readValue(
            written3, new tools.jackson.core.type.TypeReference<Result<Integer, String>>() {});
    var plans = NonEmptyMap.of("M-001", NonEmptySet.of("BASIC", "DENTAL"));
    String writtenPlans = jackson3.writeValueAsString(plans);
    NonEmptyMap<String, NonEmptySet<String>> readPlans =
        jackson3.readValue(
            writtenPlans,
            new tools.jackson.core.type.TypeReference<NonEmptyMap<String, NonEmptySet<String>>>() {});
    var ages = NonEmptyList.of(30, 7);
    NonEmptyList<Integer> readAges =
        jackson2.readValue(
            jackson2.writeValueAsString(ages),
            new com.fasterxml.jackson.core.type.TypeReference<NonEmptyList<Integer>>() {});
    NonEmptyList<Integer> readAges3 =
        jackson3.readValue(
            jackson3.writeValueAsString(ages),
            new tools.jackson.core.type.TypeReference<NonEmptyList<Integer>>() {});
    Result<Integer, ErrorContext<String>> failed = Result.<Integer, String>err("x").context("loading");
    Result<Integer, ErrorContext<String>> readFailed2 =
        jackson2.readValue(
            jackson2.writeValueAsString(failed),
            new com.fasterxml.jackson.core.type.TypeReference<
                Result<Integer, ErrorContext<String>>>() {});
    Result<Integer, ErrorContext<String>> readFailed =
        jackson3.readValue(
            jackson3.writeValueAsString(failed),
            new tools.jackson.core.type.TypeReference<Result<Integer, ErrorContext<String>>>() {});
    var partition = Result.partition(List.of(Result.<Integer, String>ok(1), Result.err("x")));
    io.github.af2b.result.Partition<Integer, String> readPartition =
        jackson3.readValue(
            jackson3.writeValueAsString(partition),
            new tools.jackson.core.type.TypeReference<
                io.github.af2b.result.Partition<Integer, String>>() {});
    String writtenUnit = jackson2.writeValueAsString(Result.ok(io.github.af2b.result.Unit.INSTANCE));
    Result<io.github.af2b.result.Unit, String> readUnit =
        jackson3.readValue(
            jackson3.writeValueAsString(Result.ok(io.github.af2b.result.Unit.INSTANCE)),
            new tools.jackson.core.type.TypeReference<Result<io.github.af2b.result.Unit, String>>() {});
    System.out.println(
        String.join(
            " ",
            written2,
            written3,
            read2.toString(),
            read3.toString(),
            retried().toString(),
            String.valueOf(counted()),
            failedCall(),
            Result.<Integer, String>err("x").context("loading").errorOptional().orElseThrow().describe(),
            ResultStages.sequenceFailFast(
                    List.of(CompletableFuture.completedFuture(Result.<Integer, String>ok(1))))
                .toCompletableFuture()
                .join()
                .toString(),
            writtenPlans,
            String.valueOf(readPlans.equals(plans)),
            String.valueOf(readAges.equals(ages)),
            String.valueOf(readAges3.equals(ages)),
            String.valueOf(readFailed2.equals(failed)),
            String.valueOf(readFailed.equals(failed)),
            String.valueOf(readPartition.equals(partition)),
            writtenUnit,
            readUnit.toString(),
            String.valueOf(notFound.getStatus())));
  }

  private static Result<Integer, String> retried() {
    var config = RetryConfig.custom().maxAttempts(2).waitDuration(Duration.ZERO).build();
    var retry = Retry.of("quotes", ResultRetries.retryingErrors(config));
    int[] calls = {0};
    java.util.function.Supplier<Result<Integer, String>> quote =
        () -> ++calls[0] == 1 ? Result.err("busy") : Result.ok(2);
    return Retry.decorateSupplier(retry, quote).get();
  }

  private static double counted() {
    var registry = new SimpleMeterRegistry();
    ResultMeter.<String>of(registry, "demo").record(Result.err("x"));
    return registry.get("demo").tag("error", "String").counter().count();
  }

  private static String failedCall() {
    Result<String, Status> call =
        GrpcResults.attempt(
            () -> {
              throw Status.UNAVAILABLE.asRuntimeException();
            });
    return call.errorOptional().orElseThrow().getCode().name();
  }
}
JAVA

"$javac" -Xlint:all -Werror --release 21 -cp "$classpath" -d "$work/classes" \
  "$work/src/demo/Main.java"

native-image --no-fallback -cp "$work/classes:$classpath" -o "$work/demo" demo.Main

actual=$("$work/demo")
if [[ $actual != "$expected" ]]; then
  echo "The native image printed '$actual' instead of '$expected'." >&2
  exit 1
fi

echo "The JSON of results and non-empty collections, Resilience4j, gRPC and Micrometer work in a native image."
