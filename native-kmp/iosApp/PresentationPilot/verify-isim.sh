#!/usr/bin/env bash
# Generates ONLY an untracked offline fixture project. No KMP substitute and no backend.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
cd "$out"
export ISIM_STANDALONE=1 ISIM_DATA="$out/device-data"
isim new PreviewWelcome --org app.hypou.fixture --tests
cd PreviewWelcome
cp "$here/../HypouPreviewWelcome.swift" PreviewWelcome/ContentView.swift
cp "$here/WelcomePilot.swift" PreviewWelcome/PreviewWelcomeApp.swift
cp "$here/WelcomeUITest.swift.in" PreviewWelcomeUITests/PreviewWelcomeUITests.swift
python3 -c 'from pathlib import Path; p=Path("PreviewWelcome.xcodeproj/project.pbxproj"); t=p.read_text(); assert "SWIFT_VERSION = 5.0;" in t; p.write_text(t.replace("SWIFT_VERSION = 5.0;", "SWIFT_VERSION = 5.0; OTHER_SWIFT_FLAGS = \"-D HYPOU_CLEANROOM\";"))'
isim build -project PreviewWelcome.xcodeproj -scheme PreviewWelcome
isim run build/PreviewWelcome.app --headless --device iphone17 --os 26 --script "wait 1;dump views $out/before.txt;shot $out/welcome.png;quit"
isim test -project PreviewWelcome.xcodeproj -scheme PreviewWelcome -only-testing:PreviewWelcomeUITests/PreviewWelcomeUITests/testOpensOnlyOnTap
printf 'Visual evidence: %s\n' "$out"
