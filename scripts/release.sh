#!/bin/sh
# Kiadas: tesztek, lint, alairt APK es AAB a dist/ mappaba.
# A kulcs a taroloon kivul van: ~/Android/zoride-release/keystore.properties
set -e
cd "$(dirname "$0")/.."
[ -f "$HOME/Android/zoride-release/keystore.properties" ] || { echo "Nincs alairo kulcs, a kiadas megszakadt."; exit 1; }
${GRADLE:-sh gradlew} --console=plain testDebugUnitTest lintDebug assembleRelease bundleRelease
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk dist/ZoRide.apk
cp app/build/outputs/bundle/release/app-release.aab dist/ZoRide.aab
sha256sum dist/ZoRide.apk dist/ZoRide.aab
