#!/usr/bin/env bash
set -euo pipefail

version=${1:?usage: check-api-compatibility.sh <version>}
release_part_of_version=${version%%-*}
head_commit=$(git rev-parse HEAD)

releases_not_tagged_on_head() {
  git tag --list 'v*' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | while read -r tag; do
    [ "$(git rev-parse "${tag}^{commit}")" = "$head_commit" ] && continue
    printf '%s\n' "${tag#v}"
  done | sort -V
}

newest_release_not_above() {
  local newest=""
  while read -r candidate; do
    [ -n "$candidate" ] || continue
    [ "$(printf '%s\n%s\n' "$candidate" "$1" | sort -V | head -1)" = "$candidate" ] || continue
    newest=$candidate
  done <<<"$(releases_not_tagged_on_head)"
  printf '%s' "$newest"
}

released=$(newest_release_not_above "$release_part_of_version")

if [ -z "$released" ]; then
  echo "nothing released before $version, nothing to compare against"
  exit 0
fi

tag="v$released"
released_api=$(mktemp)
trap 'rm -f "$released_api"' EXIT
if ! git show "${tag}:underlay/api/underlay.api" > "$released_api" 2>/dev/null; then
  echo "$tag carries no API dump, nothing to compare against"
  exit 0
fi

declarations_still_linkable() {
  awk '/^\t/ { sub(/ synthetic fun /, " fun "); print owner " ::" $0; next } /^[^}]/ { owner = $0; print }' "$1" | sort
}

removed=$(comm -13 <(declarations_still_linkable underlay/api/underlay.api) <(declarations_still_linkable "$released_api"))
if [ -z "$removed" ]; then
  echo "every declaration of $tag is still here"
  exit 0
fi

series() {
  core=${1%%-*}
  if [ "$(printf '%s' "$core" | cut -d. -f1)" = 0 ]; then
    printf '%s' "$core" | cut -d. -f1,2
  else
    printf '%s' "$core" | cut -d. -f1
  fi
}

echo "gone since $tag:"
echo "$removed"
if [ "$(series "$version")" = "$(series "$released")" ]; then
  echo "::error::$version drops declarations of $tag without leaving its release series."
  echo "::error::Until 1.0.0 a removal needs a minor bump; from 1.0.0 on, a major one."
  exit 1
fi
echo "$version leaves the $released series, so the removals are declared"
