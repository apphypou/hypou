#!/usr/bin/env bash
set -euo pipefail
p=$(cd "$(dirname "$0")" && pwd); out=${1:?new empty output dir on this local machine}
mkdir -p "$out";out=$(cd "$out" && pwd);test -z "$(ls -A "$out")"
i=${ISIM:-isim};b=com.example.HypouIngressPreview
export ISIM_HEADLESS=1 ISIM_STANDALONE=1 ISIM_DATA="$out/foreground-device" XDG_RUNTIME_DIR="$out/runtime"
mkdir -p "$XDG_RUNTIME_DIR";chmod 700 "$XDG_RUNTIME_DIR"
bash "$p/build.sh" "$out/project" > "$out/build.log" 2>&1
app="$out/project/HypouIngressPreview/build/HypouIngressPreview.app"
"$i" run "$app" --headless --device iphone17 --os 26 --script "wait 1; push $b $p/valid.apns; wait 0.4; dump views $out/denied.txt; taptext Autorizar neste simulador; wait 0.4; taptext Allow; wait 0.5; push $b $p/unrelated.apns; wait 0.5; dump views $out/wrong-thread.txt; push $b $p/valid.apns; wait 0.5; dump views $out/ringing.txt; shot $out/ringing.png; openurl hypou://chat/10000000-0000-4000-8000-000000000099; wait 0.4; dump views $out/wrong-link.txt; openurl hypou://chat/10000000-0000-4000-8000-000000000002; wait 0.4; dump views $out/right-link.txt; quit" > "$out/foreground.log" 2>&1
grep -Fq 'Aguardando evento local.' "$out/denied.txt"
grep -Fq 'Evento ignorado.' "$out/wrong-thread.txt";grep -Fq 'Não atendida.' "$out/ringing.txt"
grep -Fq 'Evento ignorado.' "$out/wrong-link.txt";grep -Fq 'Conversa local confirmada.' "$out/right-link.txt"
# Start a NEW isolated local device shell; never use the user's connected iPhone or simctl.
export ISIM_DATA="$out/shell-device" ISIM_STANDALONE=0 XDG_RUNTIME_DIR="$out/shell-runtime"
mkdir -p "$XDG_RUNTIME_DIR";chmod 700 "$XDG_RUNTIME_DIR"
"$i" install "$app" > "$out/install-fixture.log" 2>&1
"$i" boot --headless --device iphone17 --os 26 --script "wait 1; launch $b; wait 0.8; taptext Autorizar neste simulador; wait 0.4; taptext Allow; wait 0.7; home; wait 0.5; push $b $p/valid.apns; wait 0.8; dump views $out/banner.txt; tapid isim-notification-banner; wait 0.8; dump views $out/opened.txt; shot $out/opened.png; quit" > "$out/background.log" 2>&1
grep -Fq 'isim-notification-banner' "$out/background.log";grep -Fq 'Conversa local confirmada.' "$out/opened.txt"
printf '%s\n' 'PASS isolated isim foreground permission, wrong scope, inspect only, URL navigation, warm background banner + default tap.'
