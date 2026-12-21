#!/usr/bin/env bash
# Development fixture: writes only into a fresh temporary project. No HypouShared SDK, backend or auth.
set -euo pipefail
FIXTURES="$(cd "$(dirname "$0")" && pwd)"
SOURCE="$(dirname "$FIXTURES")/AccountScreen.swift"
ISIM="${ISIM:-isim}"
STAGE="${1:-LOGIN}"
case "$STAGE" in LOGIN|REGISTER|RECOVER|SIGNUP_CODE|RECOVERY_CODE|RESET_PASSWORD|PROFILE|EDIT_PROFILE|SETTINGS|DELETE_CONFIRM|DELETE_APPLE|INTERESTS|WELCOME|RESEND_ACK|RESEND_OFFLINE|PROFILE_RETRY) ;; *) echo "Unknown preview stage" >&2; exit 2;; esac
TMP="$(mktemp -d)"
cd "$TMP"
if [[ "${RUN_TESTS:-0}" == "1" ]]; then
    "$ISIM" new HypouAccountFixture --org app.hypou.fixture --tests
else
    "$ISIM" new HypouAccountFixture --org app.hypou.fixture
fi
cd HypouAccountFixture
VIEW="$(find . -type f -name ContentView.swift -print -quit)"
if [[ ! -f "$VIEW" ]]; then echo "Unsupported isim template: no ContentView.swift; project left at $PWD" >&2; exit 3; fi
# Disable Apple-only Liquid Glass style on the compatibility SDK, never on Apple builds.
# AccountScreen has a real no-framework preview; no fake KMP module is supplied.
sed 's/#if compiler(>=6.2) \&\& !HYPOU_ISIM/#if false/' "$SOURCE" > "$VIEW"
printf '\nstruct ContentView: View { var body: some View { AccountEntryPreview(initialStage:"%s") } }\n' "$STAGE" >> "$VIEW"
"$ISIM" build -project HypouAccountFixture.xcodeproj -scheme HypouAccountFixture
if [[ "${RUN_TESTS:-0}" == "1" ]]; then
    CASEFILE="$(find . -type f -name '*UITests.swift' -print -quit)"
    if [[ -z "$CASEFILE" ]]; then echo "Unsupported isim test template: no UI test case" >&2; exit 4; fi
    cp "$FIXTURES/AccountFixtureUITests.swift.in" "$CASEFILE"
    if [[ "$STAGE" != LOGIN ]]; then echo "Run automated UI tests with LOGIN; use stage flags only for manual runs" >&2; exit 5; fi
    "$ISIM" test -project HypouAccountFixture.xcodeproj -scheme HypouAccountFixture
fi
echo "Fixture built at: $PWD/build/HypouAccountFixture.app"
if [[ "${RUN_PREVIEW:-0}" == "1" ]]; then "$ISIM" run build/HypouAccountFixture.app; fi
