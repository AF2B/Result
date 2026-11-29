#!/usr/bin/env bash
# Uses the packaged jars the way a consumer would: the core on the module path and
# on the class path without the optional annotation jars, and both JSON modules on
# the module path. Run after "make check", which writes the class path of each
# module.
set -euo pipefail

readonly work="target/consumer-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
readonly expected_core="Err[error=NonEmptyList[head=second, tail=[third]]]"
readonly expected_json='{"ok":1} {"err":"x"}'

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
  "$work/json/src/demo" "$work/json/module"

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

echo "The jars work on the module path and on the class path."
