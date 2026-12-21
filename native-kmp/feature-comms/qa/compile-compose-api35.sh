#!/usr/bin/env bash
# Compile real Compose + Android source against pre-resolved official SDK / module classpath.
# Args: Android-35 jar, Kotlin compiler classpath, Compose compiler plugin jar (both 2.2.20),
# AndroidX/runtime/dependencies classpath (classes.jar from AARs), optional instrumentation deps classpath.
set -euo pipefail
sdk=${1:?API 35}; kotlin=${2:?Kotlin compiler/runtime jars}; plugin=${3:?Compose compiler}; deps=${4:?Android runtime classpath}; tests=${5:-}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$(dirname "$0")/.."
args=(-Xplugin="$plugin" -jvm-target 17 -no-stdlib -no-reflect)
mapfile -t main < <(find src/commonMain src/androidMain -name '*.kt' | sort)
java -cp "$kotlin" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler "${args[@]}" -classpath "$sdk:$kotlin:$deps" -d "$work/main" "${main[@]}"
for type in CommsScreenKt PlayMediaKt FilePickerKt AndroidVoiceRecorder; do test -s "$work/main/app/hypou/comms/$type.class"; done
echo "PASS: Android 35 + Compose production bytecode"
if [[ -n "$tests" ]]; then
  mapfile -t sources < <(find src/androidInstrumentedTest -name '*.kt' | sort)
  java -cp "$kotlin" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler "${args[@]}" -Xfriend-paths="$work/main" -classpath "$sdk:$work/main:$kotlin:$deps:$tests" -d "$work/test" "${sources[@]}"
  test -s "$work/test/app/hypou/comms/CommsUIProof.class"
  echo "PASS: separately compiled Android instrumentation bytecode (not executed)"
fi
