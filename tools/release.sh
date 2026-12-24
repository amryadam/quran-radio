#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Makes one release in build/release. It tags, pushes and publishes nothing.
#   tools/release.sh build    checks, tests and builds the commit at the tip of main on GitHub
#   (then the owner tags that commit and pushes only the tag, as the script says)
#   tools/release.sh pack     checks that the public tag is on the commit of that build, and packs it
#   (then a person runs tools/publish.sh)
# Only for the very first release, add --first-release to both.
set -eu
cd "$(dirname "$0")/.."
stop() { echo "STOP: $1" >&2; exit 1; }
property() { sed -n "s/^$1=//p" gradle.properties; }
lower() { printf '%s' "$1" | tr '[:upper:]' '[:lower:]'; }
# remote_commit REMOTE REF...: the commit of the last REF that the remote has, or nothing
remote_commit() {
    git ls-remote "$@" > "$work/refs" || stop "$1 could not be read"
    tail -n 1 "$work/refs" | cut -f 1
}

step=${1:-}
first=${2:-}
case "$step" in build | pack) ;; *) stop 'say "build" or "pack"' ;; esac
case "$first" in '' | --first-release) ;; *) stop "unknown: $first" ;; esac

version=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
code=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' app/build.gradle.kts)
tag="v$version"
source=$(property sourceAddress)
repository=$(property updateRepository)
built=build/built
out=build/release

# The app takes only digits and dots. The checks of the branches see only tags with exactly three numbers.
printf '%s\n' "$version" | grep -Eq '^[0-9]{1,4}(\.[0-9]{1,4}){2}$' ||
    stop "versionName must be three numbers with dots, like 1.0.0, and not \"$version\""
[ -n "$source" ] || stop 'sourceAddress is empty in gradle.properties'
[ -n "$repository" ] || stop 'updateRepository is empty in gradle.properties'
printf '%s\n' "$source" | grep -Eq '^https://github\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$' ||
    stop 'sourceAddress must be https://github.com/OWNER/REPOSITORY'
case "$source" in *.git) stop 'sourceAddress must not end with .git' ;; esac
[ "$(lower "$source")" != "$(lower "https://github.com/$repository")" ] || stop 'the code and the app need two repositories'
for language in en ar; do
    [ -s "release-notes/$version.$language.txt" ] || stop "release-notes/$version.$language.txt is missing"
done
[ -z "$(git status --porcelain)" ] || stop 'there are changes that are not committed'
commit=$(git rev-parse HEAD)

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

if [ "$step" = build ]; then
    # Only main is released. The tag goes to origin, and pack looks for it at sourceAddress, so both must agree.
    for remote in origin "$source"; do
        tip=$(remote_commit "$remote" refs/heads/main)
        [ "$tip" = "$commit" ] || stop "this commit is not the tip of main at $remote"
    done
    tagged=$(remote_commit "$source" "refs/tags/$tag" "refs/tags/$tag^{}")
    [ -z "$tagged" ] || [ "$tagged" = "$commit" ] || stop "$tag is already public on another commit"

    tools="${ANDROID_HOME:-}/build-tools/$(sed -n 's/^ *buildToolsVersion = "\(.*\)"$/\1/p' app/build.gradle.kts)"
    for tool in apksigner aapt2; do
        [ -x "$tools/$tool" ] || stop 'ANDROID_HOME has no build tools of this version'
    done
fi

# No car would take a version that is not newer than the one it has.
status=$(curl -sSL --proto '=https' --proto-redir '=https' -o "$work/update.json" -w '%{http_code}' \
    "https://github.com/$repository/releases/latest/download/update.json") || stop 'the published version could not be read'
case "$status" in
    200)
        [ -z "$first" ] || stop 'this is not the first release'
        published=$(python3 -I -c 'import json, sys; print(int(json.load(open(sys.argv[1]))["versionCode"]))' "$work/update.json") ||
            stop 'the published update.json cannot be read'
        [ "$code" -gt "$published" ] || stop "versionCode $code is not higher than the published $published"
        ;;
    404) [ -n "$first" ] || stop 'nothing is published yet. If this is the first release, add --first-release' ;;
    *) stop "the published version could not be read: status $status" ;;
esac

if [ "$step" = build ]; then
    # Everything that can fail comes before the tag, because a public tag cannot be taken back.
    tools/check-public.sh || stop 'something private may be in the repository'
    ./gradlew :app:clean :app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintDebug :app:assembleRelease ||
        stop 'the tests or the build failed'
    [ "$(git rev-parse HEAD) $(git status --porcelain)" = "$commit " ] || stop 'the code changed during the build'

    [ -f app/build/outputs/apk/release/app-release.apk ] || stop 'the APK is not signed'
    rm -rf "$built" "$out"
    mkdir -p "$built"
    cp app/build/outputs/apk/release/app-release.apk "$built/quran-radio.apk"
    "$tools/apksigner" verify --print-certs "$built/quran-radio.apk" > "$work/signer" || stop 'the signature is wrong'
    signer=$(sed -n 's/^.*Signer.* certificate SHA-256 digest: //p' "$work/signer" | sort -u)
    # A car refuses an update with another key, so another key must never come this far.
    [ -s tools/signer.sha256 ] || stop "tools/signer.sha256 is missing. This APK is signed with $signer"
    [ "$signer" = "$(cat tools/signer.sha256)" ] || stop "this is not the release key: $signer"
    "$tools/aapt2" dump badging "$built/quran-radio.apk" > "$built/badging.txt" || stop 'the APK cannot be read'
    (cd "$built" && shasum -a 256 quran-radio.apk badging.txt > sums.txt)
    echo "$commit" > "$built/commit.txt"
    echo "Built $tag from $commit, the tip of main."
    echo 'Now the owner tags this commit and pushes only the tag:'
    echo "  git tag $tag $commit"
    echo "  git push origin refs/tags/$tag"
    echo "Then: tools/release.sh pack${first:+ $first}"
    exit 0
fi

# GPL-3.0: whoever gets the APK must be able to get exactly its source.
[ -f "$built/commit.txt" ] || stop 'nothing is built. Run tools/release.sh build'
[ "$(cat "$built/commit.txt")" = "$commit" ] || stop 'the build came from another commit'
(cd "$built" && shasum -a 256 -c sums.txt > /dev/null 2>&1) || stop 'the build was changed'
public=$(remote_commit "$source" "refs/tags/$tag" "refs/tags/$tag^{}")
[ "$public" = "$commit" ] || stop "$source has no tag $tag on this commit"

rm -rf "$out"
mkdir -p "$out"
cp "$built/quran-radio.apk" "$out/"
# Everything in update.json is read from the real APK.
python3 -I tools/update_json.py "$out" "$version" < "$built/badging.txt"
{
    cat "release-notes/$version.en.txt"
    echo
    cat "release-notes/$version.ar.txt"
    echo
    echo "Source code of this version: $source/tree/$tag"
} > "$out/notes.md"
echo "Ready in $out. Nothing is published. A person publishes it with tools/publish.sh"
