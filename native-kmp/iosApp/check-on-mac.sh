#!/usr/bin/env bash
# Offline app graph, Simulator only. Does not install runtimes, erase devices, sign, or upload.
set -euo pipefail
usage(){ printf 'Uso: bash iosApp/check-on-mac.sh [UDID_de_simulador_iPhone_existente]\n' >&2; }
[[ $# -le 1 ]] || { usage; exit 2; }
if [[ $# -eq 1 && ! $1 =~ ^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$ ]]; then usage; exit 2; fi
[[ "$(uname -s)" == Darwin ]] || { printf 'Use um Mac com Xcode. O piloto do isim não substitui este gate.\n' >&2; exit 2; }
for tool in git java python3 xcrun xcodebuild; do command -v "$tool" >/dev/null || { echo "Falta $tool." >&2; exit 2; }; done
cd "$(dirname "$0")/.."
repo="$(git rev-parse --show-toplevel)"
dirty="$(git -C "$repo" status --porcelain --untracked-files=all -- native-kmp native-ios)"
[[ -z "$dirty" ]] || { echo 'Abra uma cópia limpa do commit (native-kmp e native-ios). Nada foi alterado.' >&2;exit 2; }
arch="$(uname -m)"
case "$arch" in arm64) kn=iosSimulatorArm64;task=linkDebugFrameworkIosSimulatorArm64;; x86_64) kn=iosX64;task=linkDebugFrameworkIosX64;; *) echo 'Arquitetura de Mac desconhecida.' >&2;exit 2;; esac
proof="$(mktemp -d "${TMPDIR:-/tmp}/hypou-xcode.XXXXXX")"
printf 'Relatórios locais: %s\n' "$proof"
stage=preflight
trap 'rc=$?; if [ "$rc" -ne 0 ]; then printf "Falha em %s (saída %s). Consulte %s; não é um build validado.\n" "$stage" "$rc" "$proof" >&2; fi' EXIT
git -C "$repo" rev-parse HEAD >"$proof/source.txt"
xcodebuild -version >"$proof/xcode.txt"
xcrun --sdk iphonesimulator --show-sdk-version >"$proof/sdk.txt"
python3 iosApp/qa/apple-receipt.py check-sdk <"$proof/sdk.txt" >/dev/null
cat "$proof/xcode.txt" "$proof/sdk.txt"; java -version
mode=build;dest="generic/platform=iOS Simulator"
if [[ $# -eq 1 ]]; then
    # Only accept an existing, available iPhone Simulator. Never act on a physical device.
    xcrun simctl list devices available --json | python3 iosApp/qa/apple-receipt.py check-simulator "$1" >"$proof/runtime.txt"
    mode=test;dest="platform=iOS Simulator,id=$1"
fi
stage=framework
./gradlew -PiosOnly=true ":bridge:$task" 2>&1 | tee "$proof/gradle.log"
framework="bridge/build/bin/$kn/debugFramework/HypouShared.framework/HypouShared"
[[ -s "$framework" ]] || { echo 'Framework estático HypouShared não foi gerado.' >&2;exit 1; }
xcrun lipo "$framework" -verify_arch "$arch"
stage=xcode
base=(-project iosApp/HypouKMP.xcodeproj -scheme HypouKMP -configuration Debug -sdk iphonesimulator
      -destination "$dest" -derivedDataPath "$proof/DerivedData" -resultBundlePath "$proof/Result.xcresult"
      CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO "ARCHS=$arch" ONLY_ACTIVE_ARCH=YES
      HYPOU_STAGING_ENABLED=NO HYPOU_STAGING_PUSH_ENABLED=NO HYPOU_STAGING_VOICE_ENABLED=NO HYPOU_STAGING_LIVEKIT_HOST= HYPOU_STAGING_HOST= HYPOU_STAGING_PUBLIC_KEY= HYPOU_PREVIEW_INFO_PLIST=Info.plist)
if [[ "$mode" == test ]]; then
    xcodebuild "${base[@]}" -parallel-testing-enabled NO \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineTabsAndExplicitDemoEntry \
      -only-testing:HypouHostUITests/HostSmokeTests/testBrandedOfflineExploreUsesProductionStage \
      -only-testing:HypouHostUITests/HostSmokeTests/testBrandedOfflineExploreClearsSeededEmptySearch \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineSignupOTPRequiresSixDigitsAndExplicitConfirmation \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineRecoveryOTPRequiresSixDigitsAndExplicitConfirmation \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineSettingsLogoutCancellationAndDeletionConsentNeverSubmit \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineMemberProfileUsesActualPortfolioAndRatings \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineSettingsPasswordNavigationChecksConfirmationWithoutSaving \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineAppleDeletionUnavailableRemainsDisabledAfterConsent \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineCommsConsentAndMessageRoundTrip \
      -only-testing:HypouHostUITests/HostSmokeTests/testBrandedOfflineMarketUsesProductionComposer \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineMarketTradeConfirmationsCancelWithoutChangingState \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineReceivedOfferAcceptAndSingleParticipantDelivery \
      -only-testing:HypouHostUITests/HostSmokeTests/testOfflineMarketIncompleteDraftCannotPublishAndReopensEmpty test 2>&1 | tee "$proof/xcode.log"
    xcrun xcresulttool get test-results summary --path "$proof/Result.xcresult" >"$proof/test-summary.json"
else
    xcodebuild "${base[@]}" build 2>&1 | tee "$proof/xcode.log"
fi
stage=artifact
app="$proof/DerivedData/Build/Products/Debug-iphonesimulator/HypouKMP.app"
xcrun lipo "$app/HypouKMP" -verify_arch "$arch"
python3 iosApp/qa/apple-receipt.py finish "$proof" "$mode" "$app" "$framework" "$arch"
printf 'Gate %s comprovado. Resumo sem credenciais: %s/receipt.json\n' "$mode" "$proof"
