#!/usr/bin/env bash
# Publishes the GitHub release of a tag with the notes of CHANGELOG.md and what
# "make release" built and signed: every jar, pom, SBOM and signature. Run after it.
set -euo pipefail

source scripts/modules.sh

readonly tag=${1:?usage: github-release.sh <tag>}
readonly version=${tag#v}
readonly notes="target/release-notes.md"

bash scripts/check-release-version.sh "$tag"
bash scripts/release-notes.sh "$version" > "$notes"

# Maven uploads each pom without leaving a copy next to its signature.
install -m 644 pom.xml "target/result-parent-$version.pom"
assets=(target/result-parent-"$version"*)
for module in "${modules[@]}"; do
  install -m 644 "$module/pom.xml" "$module/target/$module-$version.pom"
  assets+=("$module/target/$module-$version"*)
done
install -D -m 644 result-bom/pom.xml "result-bom/target/result-bom-$version.pom"
assets+=(result-bom/target/result-bom-"$version"*)

gh release create "$tag" "${assets[@]}" --title "$tag" --notes-file "$notes" --verify-tag
