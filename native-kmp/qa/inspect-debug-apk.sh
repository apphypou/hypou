#!/usr/bin/env bash
# Offline verification of the produced HYPOU preview APK. Does not install, launch, sign or upload.
set -eu
apk=${1:?Pass the assembled APK}; tools=${2:?Pass the specific Android SDK Build Tools directory}
test -f "$apk"; test -x "$tools/aapt"; test -x "$tools/apksigner"
unzip -tqq "$apk"
badging=$("$tools/aapt" dump badging "$apk")
printf '%s\n' "$badging" | grep -E "^package: name='app\.hypou\.nativepreview' "
printf '%s\n' "$badging" | grep -F "sdkVersion:'24'"
printf '%s\n' "$badging" | grep -F "targetSdkVersion:'35'"
printf '%s\n' "$badging" | grep -E "^launchable-activity: name='app\.hypou\.nativepreview\.MainActivity'"
printf '%s\n' "$badging" | grep -F "application-debuggable"
"$tools/apksigner" verify --verbose "$apk"
unzip -Z1 "$apk" | grep -E '^classes([0-9]+)?\.dex$'
sha256sum "$apk"
echo "PASS: installable-format debug artifact. No claim of install, launch, rendered UI, usability or release certification."
