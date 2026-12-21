#!/usr/bin/env bash
# Usage: bash qa/jvm-market-wave4.sh "/absolute/resolved/jars/*" /absolute/path/to/native-kmp/shared/src/commonMain/kotlin/app/hypou/shared
set -euo pipefail
cd "$(dirname "$0")/.."
CP=${1:?Provide resolved/pinned compiler, Kotlin/JUnit, serialization and Ktor + mock engine classpath}
CORE=${2:-../shared/src/commonMain/kotlin/app/hypou/shared}
EXPLORE=${3:-../feature-explore/src/commonMain/kotlin/app/hypou/explore/Explore.kt}
test -s "$EXPLORE" || { echo "Missing actual ExploreController source"; exit 2; }
if [[ "$CP" == *'/*' ]]; then CP=$(find "${CP%/\*}" -maxdepth 1 -name '*.jar' -print|sort|paste -sd: -);fi
for f in Api.kt KtorApiTransport.kt; do test -s "$CORE/$f" || { echo "Missing real A1 source: $CORE/$f";exit 2; };done
W=$(mktemp -d);trap 'rm -rf "$W"' EXIT
mapfile -t files < <(find src/commonMain src/commonTest -type f -name '*.kt'|sort)
java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$CP" -d "$W/classes" "${files[@]}" src/androidMain/kotlin/app/hypou/market/MarketFileStore.kt qa/jvm/*.kt qa/handoff/*.kt "$EXPLORE" "$CORE/Api.kt" "$CORE/KtorApiTransport.kt"
java -cp "$W/classes:$CP" org.junit.runner.JUnitCore app.hypou.market.MarketTest app.hypou.market.MarketRestartTest app.hypou.market.MarketParityTest app.hypou.market.qa.MarketA1WireTest app.hypou.market.qa.MarketExploreHandoffTest
set +e
java -cp "$W/classes:$CP" app.hypou.market.qa.MarketRestartProcessKt before-crash "$W/disk"
status=$?
set -e
test "$status" -eq 86
java -cp "$W/classes:$CP" app.hypou.market.qa.MarketRestartProcessKt after-restart "$W/disk"
