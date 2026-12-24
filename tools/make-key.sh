#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Makes the signing key of the releases, once, in the folder .quran-radio of the home folder.
# It asks for a password, does not show it, and never replaces a key that exists.
set -eu
stop() { echo "STOP: $1" >&2; exit 1; }
folder=$HOME/.quran-radio
key=$folder/release.p12
settings=$folder/signing.properties
[ ! -e "$key" ] && [ ! -e "$settings" ] || stop "there is already a key in $folder. Nothing was changed"
keytool=${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}/bin/keytool
[ -x "$keytool" ] || stop 'JDK 21 was not found. Set JAVA_HOME'

ask() {
    printf '%s' "$1" >&2
    stty -echo 2>/dev/null || true
    read -r answer || true
    stty echo 2>/dev/null || true
    echo >&2
}
trap 'stty echo 2>/dev/null || true' EXIT
trap 'exit 1' INT TERM
ask 'New password, at least 12 letters and digits: '
QURAN_RADIO_PASSWORD=$answer
# The build reads the password from a properties file, where other characters can have a meaning.
printf '%s\n' "$QURAN_RADIO_PASSWORD" | LC_ALL=C grep -Eq '^[A-Za-z0-9._-]{12,}$' ||
    stop 'use at least 12 characters: letters without accents, digits, dot, line or underline'
ask 'The same password again: '
[ "$answer" = "$QURAN_RADIO_PASSWORD" ] || stop 'the two passwords are different. Nothing was made'
export QURAN_RADIO_PASSWORD

umask 077
mkdir -p "$folder"
chmod 700 "$folder"
"$keytool" -genkeypair -keystore "$key" -storetype PKCS12 -storepass:env QURAN_RADIO_PASSWORD \
    -alias quran-radio -keyalg RSA -keysize 4096 -validity 20000 -dname 'CN=Quran Radio'
{
    echo "storeFile=$key"
    echo 'keyAlias=quran-radio'
    echo "storePassword=$QURAN_RADIO_PASSWORD"
    echo "keyPassword=$QURAN_RADIO_PASSWORD"
} > "$settings"
echo "The key is in $folder."
echo 'Copy this folder to a second safe place now, but never to GitHub. Without it, no update can ever be installed.'
