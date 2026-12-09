#!/usr/bin/env bash
# Uses the packaged jars the way a consumer would: the core on the module path and
# on the class path without the optional annotation jars, and every other module on
# the module path. Run after "make check", which writes the class path of each
# module.
set -euo pipefail

readonly work="target/consumer-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
readonly expected_core="Err[error=NonEmptyList[head=second, tail=[third]]]"
readonly expected_json='{"ok":1} {"err":"x"}'
readonly expected_extras="Right(1) 204 NO_CONTENT 2"
readonly expected_web="204 NO_CONTENT 404 1 2"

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
  tr ':' '\n' < "$module/target/classpath.txt" | grep -v -e jspecify -e error_prone -e /target/ -e io/github/af2b | paste -sd:
}

check_output() {
  local what=$1 expected=$2 actual=$3
  if [[ $actual != "$expected" ]]; then
    echo "With $what, expected '$expected' but got '$actual'." >&2
    exit 1
  fi
}

core=$(module_jar result)
jackson=$(module_jar result-jackson)
jackson3=$(module_jar result-jackson3)
readonly core jackson jackson3

mkdir -p "$work/core/src/demo" "$work/core/module" "$work/core/plain" \
  "$work/json/src/demo" "$work/json/module" "$work/extras/src/demo" "$work/extras/module" \
  "$work/web/src/demo" "$work/web/module"

cat > "$work/core/src/module-info.java" <<'JAVA'
module demo {
  requires io.github.af2b.result;
}
JAVA

cat > "$work/core/src/demo/Main.java" <<'JAVA'
package demo;

import io.github.af2b.result.Result;

public final class Main {
  private Main() {}

  public static void main(String[] arguments) {
    Result<Integer, String> first = Result.ok(1);
    Result<Integer, String> second = Result.err("second");
    Result<Integer, String> third = Result.err("third");
    System.out.println(Result.zipAll(first, second, third, (a, b, c) -> a + b + c));
  }
}
JAVA

"$javac" -Xlint:all -Werror --release 21 --module-path "$core" -d "$work/core/module" \
  "$work/core/src/module-info.java" "$work/core/src/demo/Main.java"
check_output "the core on the module path" "$expected_core" \
  "$("$java" --module-path "$core:$work/core/module" -m demo/demo.Main)"

"$javac" -Xlint:all -Werror --release 21 -cp "$core" -d "$work/core/plain" \
  "$work/core/src/demo/Main.java"
check_output "the core on the class path" "$expected_core" \
  "$("$java" -cp "$core:$work/core/plain" demo.Main)"

# Each JSON module must bring the core and its Jackson through "requires transitive".
cat > "$work/json/src/module-info.java" <<'JAVA'
module demo {
  requires io.github.af2b.result.jackson;
  requires io.github.af2b.result.jackson3;
}
JAVA

cat > "$work/json/src/demo/Main.java" <<'JAVA'
package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.af2b.result.Result;
import tools.jackson.databind.json.JsonMapper;

public final class Main {
  private Main() {}

  public static void main(String[] arguments) throws Exception {
    var jackson2 = new ObjectMapper().registerModule(new io.github.af2b.result.jackson.ResultModule());
    var jackson3 =
        JsonMapper.builder().addModule(new io.github.af2b.result.jackson3.ResultModule()).build();
    System.out.println(
        jackson2.writeValueAsString(Result.ok(1)) + " " + jackson3.writeValueAsString(Result.err("x")));
  }
}
JAVA

json_path="$core:$jackson:$jackson3:$(runtime_path result-jackson):$(runtime_path result-jackson3)"
readonly json_path

"$javac" -Xlint:all -Werror --release 21 --module-path "$json_path" -d "$work/json/module" \
  "$work/json/src/module-info.java" "$work/json/src/demo/Main.java"
check_output "both JSON modules on the module path" "$expected_json" \
  "$("$java" --module-path "$json_path:$work/json/module" -m demo/demo.Main)"

# The other modules must also bring what they need through "requires transitive".
cat > "$work/extras/src/module-info.java" <<'JAVA'
module demo {
  requires io.github.af2b.result.jqwik;
  requires io.github.af2b.result.spring;
  requires io.github.af2b.result.validation;
  requires io.github.af2b.result.vavr;
}
JAVA

cat > "$work/extras/src/demo/Main.java" <<'JAVA'
package demo;

import io.github.af2b.result.Result;
import io.github.af2b.result.jqwik.ResultArbitraries;
import io.github.af2b.result.spring.ProblemMapper;
import io.github.af2b.result.spring.ResultResponses;
import io.github.af2b.result.validation.BeanValidation;
import io.github.af2b.result.vavr.VavrResults;

public final class Main {
  private Main() {}

  public static void main(String[] arguments) {
    // Loaded, not run: the classes resolve against their libraries on the module path.
    Class<?>[] loaded = {ResultArbitraries.class, BeanValidation.class};
    var response = ResultResponses.toResponse(Result.ok(), ProblemMapper.errorResponses());
    System.out.println(
        VavrResults.toEither(Result.ok(1)) + " " + response.getStatusCode() + " " + loaded.length);
  }
}
JAVA

extras_path="$core"
for module in result-jqwik result-spring result-validation result-vavr; do
  extras_path+=":$(module_jar "$module"):$(runtime_path "$module")"
done
readonly extras_path

"$javac" -Xlint:all,-requires-automatic -Werror --release 21 --module-path "$extras_path" \
  -d "$work/extras/module" "$work/extras/src/module-info.java" "$work/extras/src/demo/Main.java"
check_output "the other modules on the module path" "$expected_extras" \
  "$("$java" --module-path "$extras_path:$work/extras/module" -m demo/demo.Main)"

# The web and Kotlin modules too; Kotlin names its module in the manifest of its jar.
cat > "$work/web/src/module-info.java" <<'JAVA'
module demo {
  requires io.github.af2b.result.jaxrs;
  requires io.github.af2b.result.kotlin;
  requires io.github.af2b.result.spring.boot;
  // result-kotlin names its module in its manifest, and an automatic module cannot require the
  // Kotlin standard library: Kotlin projects require it themselves.
  requires kotlin.stdlib;
  requires io.github.af2b.result.webflux;
}
JAVA

cat > "$work/web/src/demo/Main.java" <<'JAVA'
package demo;

import io.github.af2b.result.Result;
import io.github.af2b.result.jaxrs.Problem;
import io.github.af2b.result.kotlin.ResultExtensions;
import io.github.af2b.result.spring.boot.ResultAutoConfiguration;
import io.github.af2b.result.webflux.ProblemMapper;
import io.github.af2b.result.webflux.ResultResponseHandler;
import io.github.af2b.result.webflux.ResultResponses;

public final class Main {
  private Main() {}

  public static void main(String[] arguments) {
    // Loaded, not run: the classes resolve against their libraries on the module path.
    Class<?>[] loaded = {ResultResponseHandler.class, ResultAutoConfiguration.class};
    var response = ResultResponses.toResponse(Result.ok(), ProblemMapper.errorResponses());
    var problem = new Problem(Problem.BLANK, "Not Found", 404, null);
    System.out.println(
        response.getStatusCode()
            + " "
            + problem.status()
            + " "
            + ResultExtensions.getOrNull(Result.ok(1))
            + " "
            + loaded.length);
  }
}
JAVA

web_path="$core"
for module in result-webflux result-spring-boot result-kotlin; do
  web_path+=":$(module_jar "$module"):$(runtime_path "$module")"
done
# The server brings everything but the API, so only the API goes on the path.
web_path+=":$(module_jar result-jaxrs):$(runtime_path result-jaxrs | tr ':' '\n' | grep jakarta.ws.rs-api)"
readonly web_path

"$javac" -Xlint:all,-requires-automatic -Werror --release 21 --module-path "$web_path" \
  -d "$work/web/module" "$work/web/src/module-info.java" "$work/web/src/demo/Main.java"
check_output "the web and Kotlin modules on the module path" "$expected_web" \
  "$("$java" --module-path "$web_path:$work/web/module" -m demo/demo.Main)"

echo "The jars work on the module path and on the class path."
