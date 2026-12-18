#!/usr/bin/env bash
# Fails unless the BOM manages every published module, at the version of the build, and
# publishes with the same plugins as the build parent: the BOM has no parent to share them.
set -euo pipefail

source scripts/modules.sh

readonly bom=result-bom/pom.xml

property() {
  local pom=$1 name=$2
  sed -n "s#.*<$name>\([^<]*\)</$name>.*#\1#p" "$pom" | head -n 1
}

failures=0
fail() {
  echo "$1" >&2
  failures=$((failures + 1))
}

for module in "${modules[@]}"; do
  if ! grep -q "<artifactId>$module</artifactId>" "$bom"; then
    fail "$bom does not manage $module."
  fi
done

managed=$(grep -c "<artifactId>result[a-z0-9-]*</artifactId>" "$bom")
expected=$((${#modules[@]} + 1))
if ((managed != expected)); then
  fail "$bom names $managed artifacts instead of the BOM and its ${#modules[@]} modules."
fi

build_version=$(bash scripts/project-version.sh pom.xml result-parent)
bom_version=$(bash scripts/project-version.sh "$bom" result-bom)
if [[ $bom_version != "$build_version" ]]; then
  fail "$bom holds version '$bom_version' instead of $build_version."
fi

for plugin in gpg.plugin.version central.plugin.version; do
  if [[ $(property "$bom" "$plugin") != "$(property pom.xml "$plugin")" ]]; then
    fail "$bom sets $plugin to '$(property "$bom" "$plugin")', the build parent to '$(property pom.xml "$plugin")'."
  fi
done

if ((failures > 0)); then
  exit 1
fi
echo "The BOM manages the ${#modules[@]} modules at version $build_version."
