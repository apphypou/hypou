#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
export ISIM_DATA="$out/device-data" ISIM_STANDALONE=1
echo "Isolated pilot and results: $out"
cd "$out";isim new FourTabs --org app.hypou.fixture --tests
python3 "$here/prepare.py" "$out/FourTabs"
cd FourTabs
isim build -project FourTabs.xcodeproj -scheme FourTabs
python3 "$here/verify-journey.py" build/FourTabs.app "$out/journey"
isim test -project FourTabs.xcodeproj -scheme FourTabs -only-testing:FourTabsUITests/FourTabsUITests/testExploreTradeChatAccountAndReturn
