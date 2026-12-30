#!/bin/sh
# Checks what README.md promises: the APK asks for the two listed permissions
# only (no internet access) and holds no native code.
# Usage: scripts/check-apk.sh <apk>, with ANDROID_HOME set.
set -eu

apk=$1
aapt2=$(find "$ANDROID_HOME/build-tools" -name aapt2 | sort -V | tail -n 1)

expected="android.permission.ACCESS_HIDDEN_PROFILES
android.permission.REQUEST_DELETE_PACKAGES"
actual=$("$aapt2" dump permissions "$apk" | sed -n "s/^uses-permission.*name='\([^']*\)'.*/\1/p" | sort)
if [ "$actual" != "$expected" ]; then
    printf 'Unexpected permissions in %s:\n%s\n' "$apk" "$actual" >&2
    exit 1
fi

if unzip -l "$apk" | grep -q '\.so$'; then
    echo "Native code in $apk" >&2
    exit 1
fi

echo "$apk: no internet access, no native code"
