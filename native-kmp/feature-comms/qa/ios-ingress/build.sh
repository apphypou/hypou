#!/usr/bin/env bash
set -euo pipefail
source_dir=$(cd "$(dirname "$0")" && pwd)
policy="$source_dir/../../../../native-ios/Features/Comms/Sources/HypouComms/ChatIngress.swift"
test -s "$policy"
out=${1:?new isolated output directory};mkdir -p "$out";out=$(cd "$out" && pwd);test -z "$(ls -A "$out")"
cd "$out"; ${ISIM:-isim} new HypouIngressPreview
cd HypouIngressPreview; target=$(find . -name ContentView.swift -print -quit)
cat "$policy" "$source_dir/ContentView.swift" > "$target"
${ISIM:-isim} build -project HypouIngressPreview.xcodeproj -scheme HypouIngressPreview
