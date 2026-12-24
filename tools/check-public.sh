#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# The repository is public, and so is every old commit and tag of it. This looks for what must not be in them:
# in each line that a commit ever added, in what is staged now, and in the messages of all commits and tags.
# It prints only where something is, never the text itself, because that may be a secret.
set -eu
cd "$(dirname "$0")/.."
stop() { echo "STOP: $1" >&2; exit 1; }
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
found=0
mark=$(printf '\001')

# Each search ends in this shell and not in $(...), where a failure would only end the part inside.
# report TITLE FILE: any line is a reason to stop
report() {
    [ -s "$2" ] || return 0
    echo "$1"
    LC_ALL=C sort -u "$2"
    echo
    found=1
}
# pick PATTERN IN OUT: the numbers of the lines that match. Only status 1 means that there is none.
pick() {
    LC_ALL=C grep -nE -e "$1" "$2" > "$work/hits" || [ $? = 1 ] || stop 'the search failed'
    cut -d: -f1 "$work/hits" > "$3"
}
# search TITLE PATTERN
search() {
    pick "$2" "$work/text" "$work/numbers"
    LC_ALL=C awk 'NR == FNR { hit[$1]; next } FNR in hit' "$work/numbers" "$work/where" > "$work/places"
    report "$1" "$work/places"
}

[ "$(git rev-parse --is-shallow-repository)" = false ] || stop 'this clone does not have the whole history'
{
    git log --all -m -p -U0 --no-color --no-ext-diff --no-textconv --format="$mark%h"
    echo "${mark}staged"
    git diff --cached -U0 --no-color --no-ext-diff --no-textconv
} > "$work/diffs"
git log --all --format="$mark%h%n%B" > "$work/messages"
git for-each-ref --format="$mark%(refname:short)%0a%(contents)" refs/tags >> "$work/messages"

# "where" and "text" have the same lines: the place, and what was added there.
LC_ALL=C awk -v where="$work/where" -v text="$work/text" -v mark="$mark" '
    substr($0, 1, 1) == mark { place = substr($0, 2); inside = 0; next }
    FILENAME ~ /messages$/ { print place " message" > where; print > text; next }
    /^diff --git / { inside = 0; next }
    !inside && /^\+\+\+ / { file = substr($0, 7); next }
    /^@@ / { inside = 1; next }
    inside && /^\+/ { print place " " file > where; print substr($0, 2) > text }
' "$work/diffs" "$work/messages"
[ -s "$work/text" ] || stop 'there is nothing to search'

git -c core.quotePath=false log --all -m --format= --name-only > "$work/names"
git -c core.quotePath=false ls-files >> "$work/names"
pick '\.([jJ][kK][sS]|keystore|p12|pfx|pem|log|apk)$|(^|/)(signing|local)\.properties$|(^|/)(captures|dumps)/' \
    "$work/names" "$work/numbers"
awk 'NR == FNR { hit[$1]; next } FNR in hit' "$work/numbers" "$work/names" > "$work/places"
report 'Files that never belong here, now or in an old commit:' "$work/places"

search 'A private key or a password:' '-----BEGIN [A-Z ]*PRIVATE KEY|^(store|key)Password *='
search 'A home folder:' '/(Users|home)/[A-Za-z0-9_]'
search 'An address with a token:' 'https?://[^ ]*[?&/~](token|hdnts|hdntl|hmac|sig|signature|expires)[=~]'
search 'An address in a private network:' \
    '(^|[^0-9.])(10|192\.168|172\.(1[6-9]|2[0-9]|3[01]))(\.[0-9]{1,3}){2,3}([^0-9.]|$)'

git log --all --format='%h <%ae>%n%h <%ce>' > "$work/people"
git for-each-ref --format='%(refname:short) %(taggeremail)' refs/tags >> "$work/people"
awk '$2 != "" && $2 !~ /@users\.noreply\.github\.com>$/ { print $1 }' "$work/people" > "$work/places"
report 'An email address that is not hidden by GitHub, in these commits and tags:' "$work/places"

[ "$found" = 0 ] || stop 'do not push.'
echo 'Nothing private found.'
