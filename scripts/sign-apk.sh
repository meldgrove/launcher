#!/bin/sh
# Signs the release APK and checks that it was the right key: Android only
# installs updates that are signed with the same one.
# Usage: scripts/sign-apk.sh <unsigned apk> <signed apk>, with ANDROID_HOME,
# KEYSTORE (file) and KEYSTORE_PASSWORD set.
set -eu

# SHA-256 of the certificate, also in README.md. It never changes.
expected=ea9574d378dee701434de257bbbbf6a66577c84f2d460ecc22383a6bc96a28af

apksigner=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -n 1)
"$apksigner" sign --v4-signing-enabled false --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASSWORD --out "$2" "$1"

actual=$("$apksigner" verify --print-certs "$2" | sed -n 's/.*certificate SHA-256 digest: //p')
if [ "$actual" != "$expected" ]; then
    rm -f "$2"
    echo "Wrong key: signed with $actual instead of $expected" >&2
    exit 1
fi

echo "$2: signed with $actual"
