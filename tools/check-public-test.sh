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
password="storePass$(echo word)=hunter2"
at=$(echo @) # keeps the examples from being addresses here
key='A private key or a password:'
person='An email address of a person:'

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
new; echo "$password" > a; git add a; expect 'staged a' 'a secret that is only staged'
new; mkdir captures; echo a > captures/a; git add .; git $hidden commit -q -m a; expect 'captures/a' 'a forbidden file'

# leaks WORDS NAME CONTENT [FILE]: a commit with this content must be stopped, and the place must be named
leaks() {
    new
    # shellcheck disable=SC2059 # an example may hold bytes such as \000
    printf -- "$3\n" > "${4:-a}"
    git add .
    git $hidden commit -q -m a
    expect "$1" "$2"
    case "$said" in *" ${4:-a}"*) ;; *) echo "FAILED, $2: it does not say where"; exit 1 ;; esac
}
# passes NAME CONTENT [FILE]: this must raise no false alarm
passes() {
    new
    # shellcheck disable=SC2059 # an example may hold bytes such as \000
    printf -- "$2\n" > "${3:-a}"
    git add .
    git $hidden commit -q -m a
    expect 'Nothing private found.' "$1"
}
leaks 'A private key:' 'a private key' "-----BEGIN $(echo RSA) PRIVATE KEY-----"
leaks "$key" 'a password after spaces' "    $password"
leaks "$key" 'a password in YAML' "pass$(echo word): hunter2"
leaks "$key" 'a password in JSON' "{\"PASS$(echo WORD)\": \"hunter2\"}"
leaks "$key" 'a password beside an allowed line' "storePass$(echo word) = signing.getProperty(\"a\") ?: \"hunter2\""
passes 'a password that the build reads from its file' "  storePass$(echo word) = signing.getProperty(\"storePassword\")"
for kind in ghp gho ghu ghs ghr github_pat; do
    leaks 'A GitHub token:' "a token $kind" "a ${kind}_hunter2hunter2hunter2hunter2hunter2hun"
done
passes 'a word that ends like a token' 'laughs_at_everything_and_nobody'
leaks 'A home folder:' 'a home folder' "cd /$(echo Users)/hunter2/x"
leaks 'A home folder:' 'a home folder on Linux' "cd /$(echo home)/hunter2/x"
leaks 'An address with a token:' 'an address with a token' "https://example.org/a?$(echo token)=hunter2"
leaks 'An address in a private network:' 'a private network' "ping 192.$(echo 168).7.9"

leaks "$person" 'an email address in a file' "Write to hunter2${at}private.com."
leaks "$person" 'an email address beside an allowed one' "b${at}example.com, hunter2${at}private.com"
leaks "$person" 'a domain that only begins like an invented one' "hunter2${at}example.com.private.net"
new; git $hidden commit -q --allow-empty -m a -m "Signed-off-by: hunter2 <hunter2${at}private.com>"
expect "$person" 'an email address in a message'
passes 'addresses of nobody' "1+x${at}users.noreply.github.com noreply${at}github.com git${at}github.com:a/b \
x${at}example.com x${at}mail.example.org x${at}example.net x${at}a.example x${at}a.test x${at}a.invalid"
passes 'versions and Kotlin labels' "name${at}1.2 name${at}v1.2.3 name${at}1.2.beta this${at}Main.finish()"
passes 'short chance finds in a picture' "3${at}cVQ.IY" a.png
leaks "$person" 'an email address in a picture' "\\001hunter2${at}private.com\\000" a.png

leaks "$key" 'a file with a NUL byte' "\\000$password\\000"
leaks 'An address in a private network:' 'a number before a NUL byte' "5\\000192.$(echo 168).7.9"
leaks "$key" 'a text of two bytes for each letter' "$(echo "$password" | sed 's/./&\\000/g')"
new; echo '* -diff' > .gitattributes; echo "$password" > a; git add .; git $hidden commit -q -m a
expect "$key" 'a file that git shall not compare'
for name in a.PEM a.P12 a.KEYSTORE a.Jks a.pfx a.bks a.key a.der a.aab a.APK a.log Signing.properties local.properties; do
    new; echo a > "$name"; git add .; git $hidden commit -q -m a
    expect 'Files that never belong here' "a file $name"
done

new; git $hidden commit -q --allow-empty -m b
git clone -q --depth 1 "file://$work/r" "$work/shallow"
cd "$work/shallow"; expect 'the whole history' 'a clone without the old commits'
new; mkdir "$work/bin"; printf '#!/bin/sh\nexit 2\n' > "$work/bin/grep"; chmod +x "$work/bin/grep"
PATH="$work/bin:$PATH" expect 'the search failed' 'a search that does not work'
