#!/usr/bin/env bash
# Fails unless the CI workflow passed on main for one commit, waiting while it runs, so
# that a tag pushed too early publishes nothing. Reads the repository from gh.
set -euo pipefail

readonly commit=${1:?usage: require-green-ci.sh <commit>}
readonly workflow="ci.yml"
readonly poll_seconds=30
readonly max_polls=80

for ((poll = 1; poll <= max_polls; poll++)); do
  runs=$(gh run list --workflow "$workflow" --branch main --event push --commit "$commit" \
    --json status,conclusion,url)
  if [[ $(jq length <<< "$runs") -eq 0 ]]; then
    echo "No CI run on main for $commit yet."
  elif jq -e 'any(.status != "completed")' <<< "$runs" > /dev/null; then
    echo "CI is still running on main for $commit."
  elif jq -e 'all(.conclusion == "success")' <<< "$runs" > /dev/null; then
    echo "CI passed on main for $commit."
    exit 0
  else
    echo "CI did not pass on main for $commit: rerun it, then rerun this workflow." >&2
    jq -r '.[] | "\(.conclusion) \(.url)"' <<< "$runs" >&2
    exit 1
  fi
  sleep "$poll_seconds"
done

echo "CI did not finish on main for $commit in time." >&2
exit 1
