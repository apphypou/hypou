#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
CP=${1:?Provide absolute Kotlin/JUnit jar directory wildcard or absolute classpath}
if [[ "$CP" == *'/*' ]]; then CP=$(find "${CP%/\*}" -maxdepth 1 -name '*.jar' -print|sort|paste -sd: -);fi
W=$(mktemp -d);trap 'rm -rf "$W"' EXIT
mapfile -t files < <(find src/commonMain src/commonTest -type f -name '*.kt' ! -name A1MarketTransport.kt ! -name MarketConnection.kt|sort)
java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$CP" -d "$W/classes" "${files[@]}" src/androidMain/kotlin/app/hypou/market/MarketFileStore.kt qa/jvm/MarketRestartProcess.kt
java -cp "$W/classes:$CP" org.junit.runner.JUnitCore app.hypou.market.MarketTest app.hypou.market.MarketRestartTest
set +e
java -cp "$W/classes:$CP" app.hypou.market.qa.MarketRestartProcessKt before-crash "$W/disk"
status=$?
set -e
[[ "$status" == 86 ]] || { echo "Child process did not stop at crash checkpoint: $status";exit 1; }
java -cp "$W/classes:$CP" app.hypou.market.qa.MarketRestartProcessKt after-restart "$W/disk"
