#!/usr/bin/env bash
# Uses the packaged jar the way a consumer would, on the module path and on the
# class path, without the optional annotation jars. Run after "mvn package".
set -euo pipefail

readonly work="target/consumer-check"
readonly javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
readonly java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
readonly expected="Err[error=NonEmptyList[head=second, tail=[third]]]"

jar=""
for candidate in target/result-*.jar; do
  case $candidate in
    *-sources.jar | *-javadoc.jar) ;;
    *) jar=$candidate ;;
  esac
done

if [[ -z $jar || ! -f $jar ]]; then
  echo "Package the library first: no jar in target." >&2
  exit 1
fi

mkdir -p "$work/src/demo" "$work/module" "$work/plain"

cat > "$work/src/module-info.java" <<'JAVA'
module demo {
  requires io.github.af2b.result;
}
JAVA

cat > "$work/src/demo/Main.java" <<'JAVA'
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

check_output() {
  local mode=$1 actual=$2
  if [[ $actual != "$expected" ]]; then
    echo "On the $mode, expected '$expected' but got '$actual'." >&2
    exit 1
  fi
}

"$javac" -Xlint:all -Werror --release 21 --module-path "$jar" -d "$work/module" \
  "$work/src/module-info.java" "$work/src/demo/Main.java"
check_output "module path" "$("$java" --module-path "$jar:$work/module" -m demo/demo.Main)"

"$javac" -Xlint:all -Werror --release 21 -cp "$jar" -d "$work/plain" "$work/src/demo/Main.java"
check_output "class path" "$("$java" -cp "$jar:$work/plain" demo.Main)"

echo "The jar works on the module path and on the class path."
