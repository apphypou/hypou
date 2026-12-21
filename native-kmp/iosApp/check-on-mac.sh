#!/usr/bin/env bash
# Native preview only: no account, production calls, signing, upload or distribution.
set -euo pipefail
case "$(uname -s)" in Darwin) ;; *) printf 'Precisa de um Mac com Xcode e SDK Apple. Para testar a UI isolada use PresentationPilot/verify-isim.sh.\n' >&2; exit 2;; esac
for tool in xcrun xcodebuild; do command -v "$tool" >/dev/null || { echo "Falta $tool no Mac." >&2; exit 2; }; done
xcrun --sdk iphonesimulator --show-sdk-version
xcodebuild -version
cd "$(dirname "$0")/.."
case "$(uname -m)" in arm64) framework=linkDebugFrameworkIosSimulatorArm64;; x86_64) framework=linkDebugFrameworkIosX64;; *) echo "Arquitetura não testada";exit 2;; esac
./gradlew -PiosOnly=true ":bridge:$framework"
base=(-project iosApp/HypouKMP.xcodeproj -scheme HypouKMP -configuration Debug CODE_SIGNING_ALLOWED=NO HYPOU_STAGING_ENABLED=NO)
if [ "$#" -eq 0 ]; then
    xcodebuild "${base[@]}" -destination 'generic/platform=iOS Simulator' build
else
    # Explicit simulator selected by its UUID; never boot/erase an unspecified physical device.
    [[ "$#" -eq 1 && "$1" =~ ^[0-9A-Fa-f]{8}(-[0-9A-Fa-f]{4}){3}-[0-9A-Fa-f]{12}$ ]] || { echo "Uso: check-on-mac.sh [UDID de simulador]";exit 2; }
    xcodebuild "${base[@]}" -destination "platform=iOS Simulator,id=$1" -only-testing:HypouHostUITests test
fi
