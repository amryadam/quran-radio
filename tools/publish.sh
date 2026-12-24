#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Publishes what tools/release.sh made. Only a person runs this, never the build.
set -eu
cd "$(dirname "$0")/.."
stop() { echo "STOP: $1" >&2; exit 1; }
out=build/release
repository=$(sed -n 's/^githubRepository=//p' gradle.properties)
[ -n "$repository" ] || stop 'githubRepository is empty in gradle.properties'
# shellcheck disable=SC2012
[ "$(ls -A "$out" 2>/dev/null | sort | tr '\n' ' ')" = 'notes.md quran-radio.apk update.json ' ] ||
    stop "$out does not hold exactly the files of one release"
tag="v$(sed -n 's/^  "versionName": "\(.*\)",$/\1/p' "$out/update.json")"
sum=$(shasum -a 256 "$out/quran-radio.apk" | cut -d ' ' -f 1)
grep -q "\"sha256\": \"$sum\"" "$out/update.json" || stop 'update.json belongs to another APK'
if grep -nE '/(Users|home)/|[?&](token|sig|expires)=|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[a-z]' "$out/notes.md" "$out/update.json"; then
    stop 'the notes hold something private'
fi

cat "$out/notes.md"
printf 'Every car with this app will be offered %s from %s. Type the version to publish it: ' "$tag" "$repository"
read -r answer
[ "$answer" = "$tag" ] || stop 'nothing was published'

# A draft first: with immutable releases nothing can be added or corrected later.
gh release create "$tag" --repo "$repository" --verify-tag --draft --title "$tag" --notes-file "$out/notes.md" \
    "$out/quran-radio.apk" "$out/update.json"
uploaded=$(gh release view "$tag" --repo "$repository" --json assets --jq '.assets[].name' | sort | tr '\n' ' ')
[ "$uploaded" = 'quran-radio.apk update.json ' ] || stop "the draft holds other files: $uploaded"
gh release edit "$tag" --repo "$repository" --draft=false --latest
echo "Published. Check it: https://github.com/$repository/releases/latest"
