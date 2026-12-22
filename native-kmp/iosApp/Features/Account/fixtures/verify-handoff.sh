#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
sed -n '/^public enum AccountNextDestination:/,/^\/\/ End of pure handoff policy\./p' "$HERE/../AccountScreen.swift" > "$TMP/main.swift"
cat "$HERE/HandoffChecks.swift.fixture" >> "$TMP/main.swift"
"${SWIFTC:-swiftc}" "$TMP/main.swift" -o "$TMP/check"
"$TMP/check"
