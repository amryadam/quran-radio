#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Tries tools/release.sh and tools/publish.sh in throwaway repositories: each refusal once, and the good way.
# It needs no internet, Android SDK or key. Git reads and writes folders of this computer instead of GitHub.
# Gradle, curl, gh, the tools of the SDK and the search for private things are small stand-ins.
set -eu
tools=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
unset GIT_DIR GIT_WORK_TREE GIT_INDEX_FILE
bin="$work/bin"
sdk="$work/sdk/build-tools/37.0.0"
key=1111aaaa
passed=0

# Git takes these two folders for the two addresses.
export GIT_CONFIG_SYSTEM=/dev/null GIT_CONFIG_GLOBAL="$work/gitconfig"
git config --global user.name x
git config --global user.email 1+x@users.noreply.github.com
git config --global init.defaultBranch main
git config --global advice.detachedHead false
git config --global "url.$work/code.git.insteadOf" https://github.com/example/code
git config --global "url.$work/other.git.insteadOf" https://github.com/example/other

mkdir -p "$bin" "$sdk"
export PATH="$bin:$PATH" ANDROID_HOME="$work/sdk"
export LOG="$work/log" ANSWERS="$work/answers"
cat > "$bin/curl" <<'END'
#!/bin/sh
[ ! -f "$ANSWERS/offline" ] || exit 6
while [ $# -gt 0 ]; do
    if [ "$1" = -o ]; then file=$2; fi
    address=$1
    shift
done
[ "$address" = https://github.com/example/downloads/releases/latest/download/update.json ] || exit 3
cat "$ANSWERS/published" > "$file"
cat "$ANSWERS/status"
END
cat > "$bin/gh" <<'END'
#!/bin/sh
echo "gh $*" >> "$LOG"
[ "$2" != create ] || [ ! -f "$ANSWERS/no-upload" ] || exit 1
[ "$2" != view ] || cat "$ANSWERS/assets"
END
cat > "$sdk/apksigner" <<'END'
#!/bin/sh
[ -f "$ANSWERS/signer" ] || exit 1
echo "Signer #1 certificate SHA-256 digest: $(cat "$ANSWERS/signer")"
END
cat > "$sdk/aapt2" <<'END'
#!/bin/sh
cat "$ANSWERS/badging"
END
cat > "$work/gradlew" <<'END'
#!/bin/sh
echo "gradlew $*" >> "$LOG"
[ ! -f "$ANSWERS/red" ] || exit 1
[ ! -f "$ANSWERS/edit" ] || echo '// edited' >> app/build.gradle.kts
[ ! -f "$ANSWERS/unsigned" ] || exit 0
mkdir -p app/build/outputs/apk/release
echo 'this is the app' > app/build/outputs/apk/release/app-release.apk
END
cat > "$work/check-public.sh" <<'END'
#!/bin/sh
echo check-public >> "$LOG"
[ ! -f "$ANSWERS/private" ]
END
chmod +x "$bin"/* "$sdk"/* "$work/gradlew" "$work/check-public.sh"

commit() { git add -A && git commit -q --allow-empty -m "$1"; }
push() { git push -q origin HEAD:main; }
# change FILE FROM TO: replaces a text in a file, commits it and pushes it to main
change() {
    sed "s|$2|$3|" "$1" > "$work/changed"
    cat "$work/changed" > "$1"
    commit "Change $1"
    push
}
answer() { echo "$2" > "$ANSWERS/$1"; }

# A repository whose version 1.1.0 can be released, while 1.0.0 with the code 1 is published.
new() {
    cd "$work"
    rm -rf code other.git code.git "$ANSWERS" "$LOG"
    mkdir "$ANSWERS"
    : > "$LOG"
    git init -q --bare code.git
    git init -q --bare other.git
    git clone -q https://github.com/example/code code 2> /dev/null
    cd code
    mkdir -p app tools release-notes
    cp "$tools/release.sh" "$tools/publish.sh" "$tools/update_json.py" "$work/check-public.sh" tools/
    cp "$work/gradlew" .
    echo $key > tools/signer.sha256
    echo 'build/' > .gitignore
    printf 'updateRepository=example/downloads\nsourceAddress=https://github.com/example/code\n' > gradle.properties
    printf 'android {\n    buildToolsVersion = "37.0.0"\n    versionCode = 2\n    versionName = "1.1.0"\n}\n' > app/build.gradle.kts
    echo 'Better sound.' > release-notes/1.1.0.en.txt
    echo 'صوت أفضل.' > release-notes/1.1.0.ar.txt
    commit 'Add the app'
    push
    : > "$ANSWERS/typed"
    answer status 200
    answer published '{"versionCode": 1}'
    answer signer $key
    printf "package: name='app.quranradio' versionCode='2' versionName='1.1.0' platformBuildVersionName='17'\nminSdkVersion:'28'\n" \
        > "$ANSWERS/badging"
    printf 'update.json\nquran-radio.apk\n' > "$ANSWERS/assets"
}
tag() { git tag "$@" && git push -q origin --tags; }
built() { new; tools/release.sh build > /dev/null; }
packed() { built; tag v1.1.0; tools/release.sh pack > /dev/null; }

fail() { echo "FAILED, $1: $2"; exit 1; }
ok() { passed=$((passed + 1)); echo "ok: $1"; }
# refuses NAME WORDS COMMAND...: the command must fail, and must say why in these words
refuses() {
    name=$1 words=$2
    shift 2
    said=$("$@" 2>&1 < "$ANSWERS/typed") && fail "$name" 'it was not refused'
    case "$said" in *"STOP: $words"*) ok "$name" ;; *) fail "$name" "$said" ;; esac
}
build() { refuses "build, $1" "$2" tools/release.sh build; }
pack() { refuses "pack, $1" "$2" tools/release.sh pack; }
publish() { answer typed "$3"; refuses "publish, $1" "$2" tools/publish.sh; }
# unpublished NAME: no draft was made public
unpublished() { ! grep -q 'draft=false' "$LOG" || fail "$1" 'it was published'; ok "$1"; }

new; refuses 'no step' 'say "build" or "pack"' tools/release.sh
refuses 'an unknown word' 'unknown: --first' tools/release.sh build --first
new; change app/build.gradle.kts 1.1.0 1.1; build 'a version of two numbers' 'versionName must be three numbers'
new; change app/build.gradle.kts 1.1.0 1.1.0-rc1; build 'a version with letters' 'versionName must be three numbers'
new; change gradle.properties 'sourceAddress=.*' 'sourceAddress='; build 'no source address' 'sourceAddress is empty'
new; change gradle.properties 'updateRepository=.*' 'updateRepository='; build 'no download repository' 'updateRepository is empty'
new; change gradle.properties 'sourceAddress=.*' 'sourceAddress=https://example.com/code'
build 'a source address that is not on GitHub' 'sourceAddress must be https'
new; change gradle.properties 'example/code' 'example/code.git'; build 'a source address with .git' 'sourceAddress must not end'
new; change gradle.properties 'updateRepository=.*' 'updateRepository=Example/Code'
build 'one repository for both' 'the code and the app need two repositories'
new; git rm -q release-notes/1.1.0.ar.txt; commit 'Remove the notes'; push; build 'no Arabic notes' 'release-notes/1.1.0.ar.txt is missing'
new; echo x > new.txt; build 'something not committed' 'there are changes that are not committed'
new; commit 'Not pushed'; build 'a commit that is not on main' 'this commit is not the tip of main at origin'
new; commit 'Newer'; push; git checkout -q HEAD^; build 'an older commit of main' 'this commit is not the tip of main at origin'
new; change gradle.properties 'example/code' 'example/other'
build 'an origin that is not the source address' 'this commit is not the tip of main at https://github.com/example/other'
new; rm -rf "$work/code.git"; build 'a remote that does not answer' 'origin could not be read'
new; commit 'Newer'; push; tag v1.1.0 HEAD^; build 'a tag on another commit' 'v1.1.0 is already public on another commit'
new; change app/build.gradle.kts 37.0.0 38.0.0; build 'no build tools' 'ANDROID_HOME has no build tools'
new; answer offline x; build 'no internet' 'the published version could not be read'
new; answer status 500; build 'an error of the download address' 'the published version could not be read: status 500'
new; answer status 404; build 'nothing published' 'nothing is published yet'
new; refuses 'build, not the first release' 'this is not the first release' tools/release.sh build --first-release
new; answer published '<html>'; build 'a broken update.json' 'the published update.json cannot be read'
new; answer published '{"versionCode": 2}'; build 'the same versionCode' 'versionCode 2 is not higher than the published 2'
new; answer private x; build 'something private' 'something private may be in the repository'
new; answer red x; build 'a failed test' 'the tests or the build failed'
new; answer edit x; build 'code that changes during the build' 'the code changed during the build'
new; answer unsigned x; build 'an APK that is not signed' 'the APK is not signed'
new; rm "$ANSWERS/signer"; build 'a wrong signature' 'the signature is wrong'
new; git rm -q tools/signer.sha256; commit 'Remove the fingerprint'; push; build 'no fingerprint' 'tools/signer.sha256 is missing'
new; answer signer 2222bbbb; build 'another key' 'this is not the release key: 2222bbbb'
pack 'after a refused build' 'nothing is built'

new
said=$(tools/release.sh build)
commit=$(git rev-parse HEAD)
case "$said" in *"  git tag v1.1.0 $commit
  git push origin refs/tags/v1.1.0
Then: tools/release.sh pack") ;; *) fail 'the good build' "$said" ;; esac
[ "$(cat "$LOG")" = "check-public
gradlew :app:clean :app:testDebugUnitTest :app:verifyRoborazziDebug :app:lintDebug :app:assembleRelease" ] || fail 'the good build' "$(cat "$LOG")"
[ -z "$(git tag)$(git ls-remote --tags origin)" ] || fail 'the good build' 'it made a tag'
ok 'the good build, which tags nothing'

new; pack 'nothing built' 'nothing is built'
built; commit 'Newer'; pack 'another commit' 'the build came from another commit'
built; tag v1.1.0; echo x >> build/built/quran-radio.apk; pack 'a changed file' 'the build was changed'
built; pack 'no public tag' 'https://github.com/example/code has no tag v1.1.0 on this commit'
built; git tag v1.1.0; pack 'a tag that is not pushed' 'https://github.com/example/code has no tag v1.1.0 on this commit'
new; commit 'Newer'; push; tools/release.sh build > /dev/null; tag v1.1.0 HEAD^
pack 'a public tag on another commit' 'https://github.com/example/code has no tag v1.1.0 on this commit'
built; tag v1.1.0; answer published '{"versionCode": 2}'; pack 'published in the meantime' 'versionCode 2 is not higher'
new; sed 's/1.1.0/9.9.9/' "$ANSWERS/badging" > "$work/changed"; cat "$work/changed" > "$ANSWERS/badging"
tools/release.sh build > /dev/null; tag v1.1.0; pack 'an APK of another version' 'this is another app or another version'
new; printf '%0501d' 0 > release-notes/1.1.0.en.txt; commit 'Write long notes'; push
tools/release.sh build > /dev/null; tag v1.1.0; pack 'notes that are too long' 'the notes (en) are longer than 500'

built
git tag v1.1.0 "$(git rev-parse HEAD)"; git push -q origin refs/tags/v1.1.0
git commit -q --allow-empty -m 'Newer'; push; git checkout -q v1.1.0
tools/release.sh pack > /dev/null
python3 -I - build/release <<'END' || fail 'the good pack' 'update.json is wrong'
import hashlib, json, pathlib, sys
folder = pathlib.Path(sys.argv[1])
apk = (folder / "quran-radio.apk").read_bytes()
assert json.loads((folder / "update.json").read_text("utf-8")) == {
    "versionCode": 2, "versionName": "1.1.0", "minSdk": 28, "size": len(apk),
    "sha256": hashlib.sha256(apk).hexdigest(), "notes": {"en": "Better sound.", "ar": "صوت أفضل."},
}
END
grep -q 'https://github.com/example/code/tree/v1.1.0$' build/release/notes.md || fail 'the good pack' 'no link to the source'
! grep -q '^gh' "$LOG" || fail 'the good pack' 'it called gh'
ok 'the good pack, also while main goes on'
built; tag -a v1.1.0 -m 'Version 1.1.0'; tools/release.sh pack > /dev/null; ok 'the good pack with an annotated tag'

new; answer status 404
said=$(tools/release.sh build --first-release)
case "$said" in *'Then: tools/release.sh pack --first-release') ;; *) fail 'the first release' "$said" ;; esac
tag v1.1.0
pack 'the first release without the word' 'nothing is published yet'
tools/release.sh pack --first-release > /dev/null
ok 'the good first release'

new; publish 'nothing packed' 'build/release does not hold exactly the files' v1.1.0
packed; echo x > build/release/more.txt; publish 'one file too many' 'build/release does not hold exactly the files' v1.1.0
packed; change gradle.properties 'updateRepository=.*' 'updateRepository='; publish 'no download repository' 'updateRepository is empty' v1.1.0
packed; echo x >> build/release/quran-radio.apk; publish 'another APK' 'update.json belongs to another APK' v1.1.0
packed; printf 'see /%s/x\n' home >> build/release/notes.md; publish 'something private in the notes' 'the notes hold something private' v1.1.0
packed; publish 'another answer' 'nothing was published' yes
[ ! -s "$LOG" ] || ! grep -q '^gh' "$LOG" || fail 'publish, another answer' 'it called gh'
packed; echo more.txt >> "$ANSWERS/assets"; publish 'a draft with other files' 'the draft holds other files' v1.1.0
unpublished 'publish, that draft stays a draft'
packed; answer no-upload x
echo v1.1.0 | tools/publish.sh > /dev/null 2>&1 && fail 'publish, a failed upload' 'it was not refused'
unpublished 'publish, a failed upload'

packed
echo v1.1.0 | tools/publish.sh > /dev/null
[ "$(grep '^gh' "$LOG")" = "gh release create v1.1.0 --repo example/downloads --draft --title v1.1.0 --notes-file build/release/notes.md \
build/release/quran-radio.apk build/release/update.json
gh release view v1.1.0 --repo example/downloads --json assets --jq .assets[].name
gh release edit v1.1.0 --repo example/downloads --draft=false --latest" ] || fail 'the good publication' "$(cat "$LOG")"
ok 'the good publication, first as a draft'
echo "All $passed cases passed."
