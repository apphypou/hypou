#!/usr/bin/env bash
# No Gradle daemon, APK or network. Operates on actual checked-in source and resolved jars.
set -euo pipefail
sdk=${1:?android-35/android.jar};cp=${2:?Kotlin compiler + all runtime deps};plugin=${3:?Compose compiler 2.2.20};ui=${4:?AndroidX classes.jar classpath};core=${5:?A1 common shared source directory};testcp=${6:-}
cd "$(dirname "$0")/.."
tmp=$(mktemp -d);trap 'rm -rf "$tmp"' EXIT
args=(-Xplugin="$plugin" -no-stdlib -no-reflect -jvm-target 17)
mapfile -t main < <(find src/commonMain src/androidMain -type f -name '*.kt' | sort)
java -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler "${args[@]}" -classpath "$sdk:$cp:$ui" -d "$tmp/main" "$core/Api.kt" "$core/KtorApiTransport.kt" "${main[@]}"
for type in MarketScreenKt AndroidMarketSession MarketFileStore MarketConnection DurableMarketplace; do test -s "$tmp/main/app/hypou/market/$type.class";done
echo "PASS: ${#main[@]} Android + shared feature sources compiled with real API 35, Compose compiler; checked UI, storage, session, transport bytecode."
if [[ -n "$testcp" ]]; then
  mapfile -t tests < <(find src/androidInstrumentedTest -name '*.kt'|sort)
  java -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler "${args[@]}" -Xfriend-paths="$tmp/main" -classpath "$sdk:$tmp/main:$cp:$ui:$testcp" -d "$tmp/test" "${tests[@]}"
  test -s "$tmp/test/app/hypou/market/MarketNativeUITest.class"
  echo "PASS: Android Compose instrumentation test bytecode produced (not executed)."
fi
