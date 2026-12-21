#!/usr/bin/env bash
# Typecheck actual common source, HTTP/WS and MediaRecorder adapters, NOT Compose or an APK.
# Usage: bash qa/compile-android-api35.sh "$ANDROID_HOME/platforms/android-35/android.jar" "$KOTLIN_AND_OKHTTP_JARS"
set -euo pipefail
sdk=${1:?path to real android-35/android.jar}
cp=${2:?colon-separated existing Kotlin 2.2.20 compiler, stdlib, annotations, coroutines, OkHttp 4.12.0 and Okio jars}
test -s "$sdk"
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mapfile -t common < <(find src/commonMain -name '*.kt' | sort)
dir=src/androidMain/kotlin/app/hypou/comms
java -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$sdk:$cp" -d "$tmp" "${common[@]}" "$dir"/{AndroidChatFiles,AndroidCommsGateway,AndroidChatRealtime,AndroidVoiceRecorder}.kt
test -s "$tmp/app/hypou/comms/AndroidVoiceRecorder.class"
echo "PASS: real API 35 typecheck (recorder + authenticated transport adapters)."
