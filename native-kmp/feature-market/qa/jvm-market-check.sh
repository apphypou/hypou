#!/usr/bin/env bash
# Run without touching production, using a prepared Kotlin/JUnit classpath.
# Example: bash qa/jvm-market-check.sh "/path/to/pinned/jars/*" [--mutate]
set -euo pipefail
cd "$(dirname "$0")/.."
CP=${1:?Provide an absolute compiler and test classpath}; MODE=${2:-normal}
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
mapfile -t files < <(find src/commonMain src/commonTest -type f -name '*.kt' ! -name A1MarketTransport.kt ! -name MarketConnection.kt | sort)
case "$MODE" in
normal) ;;
--mutate)
 for i in "${!files[@]}"; do
  if [[ ${files[$i]} == */Marketplace.kt ]]; then
   sed 's/if(registered()) return/if(false) return/' "${files[$i]}" > "$WORK/Marketplace.kt"
   cmp -s "$WORK/Marketplace.kt" "${files[$i]}" && { echo 'Mutation not applied'; exit 2; }
   files[$i]="$WORK/Marketplace.kt"
  fi
 done;;
*) echo 'Invalid mode'; exit 2;;
esac
# Expand the wildcard for the Kotlin command-line compiler, which does not expand Java classpath wildcards.
if [[ "$CP" == *'/*' ]]; then
 CP=$(find "${CP%/\*}" -maxdepth 1 -name '*.jar' -print | sort | paste -sd: -)
fi
java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$CP" -d "$WORK/classes" "${files[@]}"
if [[ "$MODE" == normal ]]; then
 java -cp "$WORK/classes:$CP" org.junit.runner.JUnitCore app.hypou.market.MarketTest
else
 set +e
 java -cp "$WORK/classes:$CP" org.junit.runner.JUnitCore app.hypou.market.MarketTest > "$WORK/results" 2>&1
 status=$?
 set -e
 cat "$WORK/results"
 test "$status" -eq 1
 grep -q 'registeredUploadsAreNeverReuploaded(app.hypou.market.MarketTest)' "$WORK/results"
 grep -q 'Tests run: 10,  Failures: 1' "$WORK/results"
 echo 'Expected mutation killed (1/1): duplicate photo upload.'
fi
