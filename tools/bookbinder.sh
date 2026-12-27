#!/usr/bin/env bash
# Builds the versions of Bookbinder and Stashbook from gradle.properties and puts them into the local Maven repository.
set -euo pipefail
properties=$(realpath "$(dirname "$0")/../gradle.properties")
folder=$(mktemp -d)
trap 'rm -rf "$folder"' EXIT
# Otherwise they would take the tag GitHub builds Buildbook for as their own.
unset GITHUB_REF_TYPE GITHUB_REF_NAME

# Name and repository
download() {
    local version
    version=$(sed -n "s/^$1_version=//p" "$properties")
    git -c advice.detachedHead=false clone --quiet --depth 1 --branch "v$version" "$2" "$folder/$1"
}

download bookbinder "${BOOKBINDER_REPOSITORY:-https://github.com/tinyoverflow/minecraft-mod-bookbinder.git}"
(cd "$folder/bookbinder" && ./gradlew publishToMavenLocal)
download stashbook "${STASHBOOK_REPOSITORY:-https://github.com/tinyoverflow/minecraft-mod-stashbook.git}"
# It can need another version of Bookbinder.
(cd "$folder/stashbook" && tools/bookbinder.sh && ./gradlew publishToMavenLocal)
