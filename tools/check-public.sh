#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# The repository is public, and so is every old commit and tag of it. This looks for what must not be in them:
# in each line that a commit ever added, in what is staged now, and in the messages of all commits and tags.
# It prints only where something is, never the text itself, because that may be a secret.
# The names and addresses that commits and tags carry as author, committer and tagger are public by choice, so they
# are not checked. An address in a file or in the text of a message is.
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
    LC_ALL=C grep -anE -e "$1" "$2" > "$work/hits" || [ $? = 1 ] || stop 'the search failed'
    LC_ALL=C cut -d: -f1 "$work/hits" > "$3"
}
# search TITLE PATTERN [ALLOWED]: ALLOWED is for a find in small letters, followed by the mark and its place
search() {
    pick "$2" "$work/text" "$work/numbers"
    if [ -n "${3:-}" ]; then
        # A line may hold several finds, and one that is not allowed is enough.
        pattern=$2 allowed=$3 LC_ALL=C awk -v mark="$mark" '
            NR == FNR { number = $0; sub(/:.*/, "", number); line[number] = substr($0, length(number) + 2); next }
            FNR in line {
                rest = line[FNR]
                while (match(rest, ENVIRON["pattern"])) {
                    find = tolower(substr(rest, RSTART, RLENGTH) mark $0)
                    if (find !~ ENVIRON["allowed"]) { print FNR; next }
                    rest = substr(rest, RSTART + RLENGTH)
                }
            }
        ' "$work/hits" "$work/where" > "$work/numbers"
    fi
    LC_ALL=C awk 'NR == FNR { hit[$1]; next } FNR in hit' "$work/numbers" "$work/where" > "$work/places"
    report "$1" "$work/places"
}

[ "$(git rev-parse --is-shallow-repository)" = false ] || stop 'this clone does not have the whole history'
{
    git log --all -m -p -U0 --text --no-color --no-ext-diff --no-textconv --format="$mark%h"
    echo "${mark}staged"
    git diff --cached -U0 --text --no-color --no-ext-diff --no-textconv
} > "$work/raw"
LC_ALL=C tr '\000' '\002' < "$work/raw" > "$work/diffs" # awk and grep would end a line at a NUL byte
git log --all --format="$mark%h%n%B" > "$work/messages"
git for-each-ref --format="$mark%(refname:short)%0a%(contents)" refs/tags >> "$work/messages"

# "where" and "text" have the same lines: the place, and what was added there.
# A line with NUL bytes is there twice: with spaces for them, and without them, as in a text of two bytes a letter.
LC_ALL=C awk -v where="$work/where" -v text="$work/text" -v mark="$mark" '
    function add(at, line, spaced) {
        spaced = line
        if (gsub(/\002/, " ", spaced)) { print at > where; print spaced > text; gsub(/\002/, "", line) }
        print at > where; print line > text
    }
    substr($0, 1, 1) == mark { place = substr($0, 2); inside = 0; next }
    FILENAME ~ /messages$/ { add(place " message", $0); next }
    /^diff --git / { inside = 0; next }
    !inside && /^\+\+\+ / { file = substr($0, 7); next }
    /^@@ / { inside = 1; next }
    inside && /^\+/ { add(place " " file, substr($0, 2)) }
' "$work/diffs" "$work/messages"
[ -s "$work/text" ] || stop 'there is nothing to search'

git -c core.quotePath=false log --all -m --format= --name-only > "$work/names"
git -c core.quotePath=false ls-files >> "$work/names"
LC_ALL=C tr '[:upper:]' '[:lower:]' < "$work/names" > "$work/small"
pick '\.(jks|bks|keystore|p12|pfx|pem|key|der|log|apk|aab)$|(^|/)(signing|local)\.properties$|(^|/)(captures|dumps)/' \
    "$work/small" "$work/numbers"
awk 'NR == FNR { hit[$1]; next } FNR in hit' "$work/numbers" "$work/names" > "$work/places"
report 'Files that never belong here, now or in an old commit:' "$work/places"

search 'A private key:' '-----BEGIN [A-Z ]*PRIVATE KEY'
# Allowed is only what says where a password is, in the build, in tools/make-key.sh and in a workflow,
# and the invented one of tools/check-public-test.sh.
# shellcheck disable=SC2016 # the variables are part of the pattern
search 'A private key or a password:' \
    '[Pp][Aa][Ss][Ss]([Ww][Dd]|[Ww][Oo][Rr][Dd]|[Pp][Hh][Rr][Aa][Ss][Ee])["'\''\\]*[[:space:]]*[:=][[:space:]]*["'\''\\]*[^[:space:]"'\''\\=].*' \
    '^[a-z]+ *[:=] *(signing\.getproperty\("[a-z]+"\)|\$(answer|quran_radio_password)"?|\$\(openssl rand -hex [0-9]+\)|\$[{][{] secrets\.[a-z_]+ [}][}]|"storepass\$\(echo word\)=hunter2")'"$mark"
search 'A GitHub token:' '(gh[pousr]|github_pat)_[A-Za-z0-9_]{30}'
search 'A home folder:' '/(Users|home)/[A-Za-z0-9_]'
search 'An address with a token:' 'https?://[^ ]*[?&/~](token|hdnts|hdntl|hmac|sig|signature|expires)[=~]'
search 'An address in a private network:' \
    '(^|[^0-9.])(10|192\.168|172\.(1[6-9]|2[0-9]|3[01]))(\.[0-9]{1,3}){2,3}([^0-9.]|$)'
# Allowed are addresses of nobody: hidden ones, GitHub itself, invented domains and the example in the standards.
# Versions and Kotlin labels only look like addresses, and so do a few chance bytes of a picture.
# In these patterns $ is where the address ends and its place begins.
nobody='@users\.noreply\.github\.com$|^(noreply|git)@github\.com$|^a@b\.com$'
invented='[@.]example\.(com|org|net)$|\.(example|test|invalid)$'
other='@v?[0-9]+\.[0-9]|^(this|super)@'
picture='^([^@][^@]?@|[^@]*@[^.][^.]?\.)[^$]*$.*\.(png|jpe?g|webp|jar|ttf|otf)END'
search 'An email address of a person:' \
    '[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)*\.[A-Za-z][A-Za-z]+' \
    "$(printf '%s\n' "$nobody|$invented|$other|$picture" | sed "s/[$]/$mark/g; s/END/$/")"

[ "$found" = 0 ] || stop 'do not push.'
echo 'Nothing private found.'
