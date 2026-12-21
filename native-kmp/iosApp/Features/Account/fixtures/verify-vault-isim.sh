#!/usr/bin/env bash
# Exclusively disposable emulator data. No fake Security or authenticated HypouShared module.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
TMP="$(mktemp -d)"
export ISIM_DATA="$TMP/device-data" ISIM_STANDALONE=1
ISIM="${ISIM:-isim}"
cd "$TMP"
"$ISIM" new HypouVaultFixture --org app.hypou.fixture
cd HypouVaultFixture
VIEW="$(find . -name ContentView.swift -print -quit)"
[[ -n "$VIEW" ]]
cat "$HERE/../AccountKeychain.swift" "$HERE/VaultFixture.swift.in" > "$VIEW"
"$ISIM" build -project HypouVaultFixture.xcodeproj -scheme HypouVaultFixture
for stage in 1 2 3; do
    "$ISIM" run build/HypouVaultFixture.app --device iphone15 --headless --script "wait 1; dump views $TMP/vault-$stage.txt; shot $TMP/vault-$stage.png; quit" > "$TMP/vault-$stage.log" 2>&1
    grep -q "KEYCHAIN FIXTURE PASS 13/13 • COLD $stage/3" "$TMP/vault-$stage.txt" || { echo "Keychain fixture failed on cold start $stage; evidence: $TMP" >&2; exit 1; }
done
echo "PASS: 13 vault assertions plus write/read/delete across 3 fresh app launches. Evidence: $TMP"
