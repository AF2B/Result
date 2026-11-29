#!/usr/bin/env bash
# Builds a GraalVM native image that writes and reads results with both JSON
# modules, then runs it: the library holds no reflection a native image cannot
# see. Run after "make native" has packaged the modules and written their class
# paths; needs native-image on the PATH.
set -euo pipefail

readonly work="target/native-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly expected='{"ok":1} {"err":"x"} Ok[value=1] Err[error=x]'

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
    | grep -v -e jspecify -e error_prone -e /target/ -e io/github/af2b | paste -sd:
}

classpath="$(module_jar result):$(module_jar result-jackson):$(module_jar result-jackson3)"
classpath+=":$(runtime_path result-jackson):$(runtime_path result-jackson3)"
readonly classpath

mkdir -p "$work/src/demo" "$work/classes"

cat > "$work/src/demo/Main.java" <<'JAVA'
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
    String written2 = jackson2.writeValueAsString(Result.ok(1));
    String written3 = jackson3.writeValueAsString(Result.err("x"));
    Result<Integer, String> read2 =
        jackson2.readValue(
            written2, new com.fasterxml.jackson.core.type.TypeReference<Result<Integer, String>>() {});
    Result<Integer, String> read3 =
        jackson3.readValue(
            written3, new tools.jackson.core.type.TypeReference<Result<Integer, String>>() {});
    System.out.println(written2 + " " + written3 + " " + read2 + " " + read3);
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

echo "Both JSON modules work in a native image."
