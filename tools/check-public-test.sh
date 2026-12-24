#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# shellcheck disable=SC2086,SC2116
# Tries tools/check-public.sh on throwaway repositories. Every example is put together here, so that this file
# holds nothing that the check would find.
set -eu
script=$(cd "$(dirname "$0")" && pwd)/check-public.sh
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null
hidden='-c user.name=x -c user.email=1+x@users.noreply.github.com'
own='-c user.name=x -c user.email=x@private.example'
password="storePass$(echo word)=hunter2"

new() {
    rm -rf "$work/r"
    mkdir -p "$work/r/tools"
    cd "$work/r"
    git init -q -b main
    cp "$script" tools/
    git add -A
    git $hidden commit -q -m 'Add the check'
}
# expect WORDS NAME: the check must say WORDS, must fail unless they are good news, and must not show the secret
expect() {
    said=$(sh tools/check-public.sh 2>&1) && status=0 || status=$?
    good=1
    case "$1" in Nothing*) good=0 ;; esac
    case "$said" in *hunter2*) echo "FAILED, $2: it shows the secret"; exit 1 ;; esac
    case "$said" in *"$1"*) [ "$status" = "$good" ] && echo "ok: $2" && return ;; esac
    echo "FAILED, $2: status $status, $said"
    exit 1
}

new; expect 'Nothing private found.' 'a clean repository'
new; echo "$password" > a; git add a; git $hidden commit -q -m a; git rm -q a; git $hidden commit -q -m b
expect 'A private key or a password:' 'a secret that was added and then deleted'
new; git $hidden commit -q --allow-empty -m "$password"; expect 'A private key or a password:' 'a secret in a message'
new; git $hidden tag -a v1 -m "$password"; expect 'v1 message' 'a secret in the message of a tag'
new; git $own tag -a v1 -m one; expect 'An email address' 'a tag with a personal address'
new; git $own commit -q --allow-empty -m a; expect 'An email address' 'a commit with a personal address'
new; echo "$password" > a; git add a; expect 'staged a' 'a secret that is only staged'
new; mkdir captures; echo a > captures/a; git add .; git $hidden commit -q -m a; expect 'captures/a' 'a forbidden file'
new; mkdir "$work/bin"; printf '#!/bin/sh\nexit 2\n' > "$work/bin/grep"; chmod +x "$work/bin/grep"
PATH="$work/bin:$PATH" expect 'the search failed' 'a search that does not work'
