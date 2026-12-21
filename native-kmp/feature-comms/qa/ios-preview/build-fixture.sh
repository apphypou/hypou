#!/usr/bin/env bash
set -euo pipefail
# Build into a fresh private directory; never use the signed-in mobile target or install anything.
ISIM=${ISIM:-isim}
which "$ISIM" >/dev/null || { echo "Provide an existing isim 0.36.0 executable in ISIM or PATH."; exit 2; }
src=$(cd "$(dirname "$0")" && pwd)
production="$src/../../../iosApp/Features/Comms/CallPanel.swift"
test -s "$production"
out=${1:?pass a NEW, empty output directory}; mkdir -p "$out"; out=$(cd "$out" && pwd)
test -z "$(ls -A "$out")" || { echo "Refusing to replace an existing project."; exit 2; }
cd "$out"
if [[ ${WITH_UI_TESTS:-0} == 1 ]]; then "$ISIM" new HypouCommsPreview --tests; else "$ISIM" new HypouCommsPreview; fi
cd HypouCommsPreview
target=$(find . -name ContentView.swift -print -quit); test -n "$target"
# Named-source pbxproj templates also work: concatenate the exact sources into their known file.
cat "$production" "$src/ContentView.swift" > "$target"
"$ISIM" build -project HypouCommsPreview.xcodeproj -scheme HypouCommsPreview

if [[ ${WITH_UI_TESTS:-0} == 1 ]]; then
    cp "$src/CommsPreviewUITests.swift" HypouCommsPreviewUITests/HypouCommsPreviewUITests.swift
    "$ISIM" test -project HypouCommsPreview.xcodeproj -scheme HypouCommsPreview -only-testing:HypouCommsPreviewUITests/CommsPreviewUITests
fi
