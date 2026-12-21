#!/usr/bin/env bash
set -euo pipefail
src=$(cd "$(dirname "$0")" && pwd)
p="$src/../../../../native-ios/Features/Comms/Sources/HypouComms"
out=${1:?supply a new empty output directory};mkdir -p "$out";out=$(cd "$out" && pwd);test -z "$(ls -A "$out")"
export ISIM_STANDALONE=1 ISIM_HEADLESS=1 ISIM_DATA="$out/device" XDG_RUNTIME_DIR="$out/runtime";mkdir -p "$XDG_RUNTIME_DIR";chmod 700 "$XDG_RUNTIME_DIR"
export HOME="$out/home" XDG_CACHE_HOME="$out/cache" CLANG_MODULE_CACHE_PATH="$out/modcache";mkdir -p "$HOME" "$XDG_CACHE_HOME" "$CLANG_MODULE_CACHE_PATH"
i=${ISIM:-isim};cd "$out";"$i" new HypouSupportPreview
cd HypouSupportPreview; t=$(find . -name ContentView.swift -print -quit)
# Only type required from the Foundation model. No replacement for KMP/Comms/backend.
{ echo 'import Foundation';sed -n '/^public enum CommsError:/p' "$p/Contracts.swift";cat "$p/Support.swift" "$p/SupportPanel.swift" "$src/ContentView.swift"; } >"$t"
"$i" build -project HypouSupportPreview.xcodeproj -scheme HypouSupportPreview >"$out/build.log" 2>&1
"$i" run build/HypouSupportPreview.app --headless --device iphone17 --os 26 --script "wait 1; taptext Abrir ajuda de demonstração; wait 0.5; dump views $out/initial.txt; taptext Abrir aplicativo de e-mail; wait 0.5; dump views $out/fallback.txt; taptext Copiar endereço de e-mail; wait 0.5; dump views $out/copied.txt; shot $out/contact.png; taptext Fechar; wait 0.5; taptext Abrir denúncia simulada; wait 0.5; taptext Enviar denúncia; wait 0.5; dump views $out/uncertain.txt; taptext Verificar envio; wait 0.7; dump views $out/verified.txt; shot $out/verified.png; quit" >"$out/ui.log" 2>&1
grep -Fq 'hypouapp@gmail.com' "$out/initial.txt"
grep -Fq 'Não foi possível abrir' "$out/fallback.txt"
grep -Fq 'Endereço copiado.' "$out/copied.txt"
grep -Fq 'Verificar envio' "$out/uncertain.txt";grep -Fq 'Escritas simuladas: 1' "$out/verified.txt";grep -Fq 'Verificações locais: 1' "$out/verified.txt"
echo 'PASS: visible contact, denied handoff + copy fallback in isolated local fixture.'
