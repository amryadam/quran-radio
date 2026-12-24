#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Makes the signing key of the releases, once, in the folder .quran-radio of the home folder.
# The key file needs a password, so this makes a random one and keeps it beside the key, where the build reads it.
# It never replaces a key that exists, and never shows the password.
set -eu
stop() { echo "STOP: $1" >&2; exit 1; }
folder=$HOME/.quran-radio
key=$folder/release.p12
settings=$folder/signing.properties
[ ! -e "$key" ] && [ ! -e "$settings" ] || stop "there is already a key in $folder. Nothing was changed"
keytool=${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}/bin/keytool
[ -x "$keytool" ] || stop 'JDK 21 was not found. Set JAVA_HOME'
QURAN_RADIO_PASSWORD=$(openssl rand -hex 24)
[ "${#QURAN_RADIO_PASSWORD}" = 48 ] || stop 'no random password could be made'
export QURAN_RADIO_PASSWORD

umask 077
mkdir -p "$folder"
chmod 700 "$folder"
"$keytool" -genkeypair -keystore "$key" -storetype PKCS12 -storepass:env QURAN_RADIO_PASSWORD \
    -alias quran-radio -keyalg RSA -keysize 4096 -validity 20000 -dname 'CN=Quran Radio' 2>/dev/null ||
    stop 'the key could not be made'
{
    echo "storeFile=$key"
    echo 'keyAlias=quran-radio'
    echo "storePassword=$QURAN_RADIO_PASSWORD"
    echo "keyPassword=$QURAN_RADIO_PASSWORD"
} > "$settings"
echo "The key is in $folder."
echo 'Copy this folder to a second safe place now, but never to GitHub. Without it, no update can ever be installed.'
