#!/usr/bin/env bash
# Development fixture: writes only into a fresh temporary project. No HypouShared SDK, backend or auth.
set -euo pipefail
SOURCE="$(cd "$(dirname "$0")/.." && pwd)/AccountScreen.swift"
ISIM="${ISIM:-isim}"
STAGE="${1:-LOGIN}"
case "$STAGE" in LOGIN|REGISTER|RECOVER|RECOVERY_CODE|RESET_PASSWORD) ;; *) echo "Unknown preview stage" >&2; exit 2;; esac
TMP="$(mktemp -d)"
cd "$TMP"
"$ISIM" new HypouAccountFixture --org app.hypou.fixture
cd HypouAccountFixture
VIEW="$(find . -type f -name ContentView.swift -print -quit)"
if [[ ! -f "$VIEW" ]]; then echo "Unsupported isim template: no ContentView.swift; project left at $PWD" >&2; exit 3; fi
# Disable Apple-only Liquid Glass style on the compatibility SDK, never on Apple builds.
# AccountScreen has a real no-framework preview; no fake KMP module is supplied.
sed 's/#if compiler(>=6.2) \&\& !HYPOU_ISIM/#if false/' "$SOURCE" > "$VIEW"
printf '\nstruct ContentView: View { var body: some View { AccountEntryPreview(initialStage:"%s") } }\n' "$STAGE" >> "$VIEW"
"$ISIM" build -project HypouAccountFixture.xcodeproj -scheme HypouAccountFixture
echo "Fixture built at: $PWD/build/HypouAccountFixture.app"
if [[ "${RUN_PREVIEW:-0}" == "1" ]]; then "$ISIM" run build/HypouAccountFixture.app; fi
