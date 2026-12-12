#!/usr/bin/env bash
# Runs the JMH benchmarks of ResultBenchmark with the allocation profiler and
# compares the bytes each operation allocates with the baseline. Unlike time,
# allocation per operation does not depend on the machine, only on the JDK, so a
# rise is a change in the code. Run after "make bench-build".
#
#   scripts/check-allocation.sh           fails on a benchmark that allocates more
#   scripts/check-allocation.sh --update  rewrites the baseline from this run
set -euo pipefail

readonly baseline="benchmarks/allocation-baseline.json"
readonly results="benchmarks/target/allocation.json"
# Below the smallest object: any new object on the path of an operation trips it.
readonly slack_bytes=8

java_major=$(java -XshowSettings:properties -version 2>&1 \
  | awk -F' = ' '/java.specification.version/ {print $2}')
readonly java_major

# Five warmup iterations give the JIT time to remove the objects it can on a slow
# runner as well. Each fork is a JVM of its own, whose compiler may decide against
# removing an object: two forks let the least of them stand for the code.
java -jar benchmarks/target/benchmarks.jar ResultBenchmark -prof gc -f 2 -wi 5 -i 3 -w 1s -r 1s \
  -rf json -rff "$results" > /dev/null

# Bytes per operation of each benchmark, by method name: the least of its
# iterations in every fork, as an iteration that still runs code the JIT has not
# optimized can only allocate more, never less.
measured=$(jq --arg jdk "$java_major" '{jdk: $jdk, bytesPerOperation: (map({
    key: (.benchmark | split(".") | last),
    value: (.secondaryMetrics["gc.alloc.rate.norm"].rawData | flatten | min | . * 10 | round / 10)
  }) | from_entries)}' "$results")
readonly measured

if [[ ${1:-} == --update ]]; then
  echo "$measured" > "$baseline"
  echo "Wrote $baseline for JDK $java_major."
  exit 0
fi

expected_jdk=$(jq -r .jdk "$baseline")
if [[ $expected_jdk != "$java_major" ]]; then
  echo "The baseline is for JDK $expected_jdk, not $java_major: object sizes differ." >&2
  exit 1
fi

report=$(jq -rn --argjson base "$(cat "$baseline")" --argjson now "$measured" \
  --argjson slack "$slack_bytes" '
  $base.bytesPerOperation | to_entries[] | .key as $name | .value as $before
  | ($now.bytesPerOperation[$name] // null) as $after
  | if $after == null then "MISSING \($name): the benchmark no longer runs"
    elif $after > $before + $slack then "MORE \($name): \($before) -> \($after) bytes per operation"
    elif $after < $before - $slack then "LESS \($name): \($before) -> \($after) bytes per operation"
    else empty end')
readonly report

if [[ -n $report ]]; then
  echo "$report"
fi
if grep -q -e '^MORE' -e '^MISSING' <<< "$report"; then
  echo "Allocation rose: find the new object, or run 'make bench-baseline' if it is meant." >&2
  exit 1
fi
if [[ -n $report ]]; then
  echo "Allocation fell: run 'make bench-baseline' to keep the gain."
fi
echo "Allocation per operation matches $baseline."
