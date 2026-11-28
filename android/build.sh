#!/usr/bin/env bash
# Builds OpenBlast.apk without the Android SDK. Needs python3 and a JDK (keytool, jarsigner).
# Usage: android/build.sh [path/to/keystore]   (a new key is made if none exists)
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
KS="${1:-build/openblast.keystore}"
PASS="${OPENBLAST_KEY_PASS:-openblast}"
# app copy of the game: same page, pinch-zoom off
sed 's/content="width=device-width,initial-scale=1"/content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/' ../web/index.html > build/index.html
python3 build.py build/unsigned.apk build/index.html icon.png
python3 verify.py build/unsigned.apk.dex > /dev/null
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass "$PASS" -keypass "$PASS" -alias openblast \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Open Blast"
fi
cp build/unsigned.apk build/OpenBlast.apk
jarsigner -keystore "$KS" -storepass "$PASS" -digestalg SHA-256 -sigalg SHA256withRSA build/OpenBlast.apk openblast
jarsigner -verify build/OpenBlast.apk
echo "Built android/build/OpenBlast.apk"
