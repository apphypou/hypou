#!/usr/bin/env bash
# One ephemeral hosted runner/AVD, one boot, offline synthetic journeys only.
set -euo pipefail
: "${ANDROID_HOME:?}" "${RUNNER_TEMP:?}" "${GITHUB_WORKSPACE:?}"
cd "$GITHUB_WORKSPACE/native-kmp"
[[ -c /dev/kvm ]] || { echo 'Blocked: no KVM on this runner'; exit 2; }
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
  sudo setfacl -m "u:$(id -un):rw" /dev/kvm
fi
[[ -r /dev/kvm && -w /dev/kvm ]]
# Official ubuntu-24.04 runner installs CLI under cmdline-tools/latest; PATH is not guaranteed.
cli="$ANDROID_HOME/cmdline-tools/latest/bin"
sdkmanager="$cli/sdkmanager"
avdmanager="$cli/avdmanager"
adb_bin="$ANDROID_HOME/platform-tools/adb"
emulator_bin="$ANDROID_HOME/emulator/emulator"
[[ -x "$sdkmanager" && -x "$avdmanager" && -x "$adb_bin" ]]
"$sdkmanager" --version
"$adb_bin" version
export PATH="$ANDROID_HOME/platform-tools:$cli:$PATH"
image='system-images;android-35;google_apis;x86_64'
# Hosted SDK licenses only; do not accept new terms or install Play Store images.
"$sdkmanager" --sdk_root="$ANDROID_HOME" 'emulator' "$image" </dev/null
[[ -x "$emulator_bin" ]]
# Ubuntu Noble AMD64 libpulse0 provides libpulse.so.0; no audio daemon or host capture.
# The emulator's ELF dependency is required even with the guest launched -no-audio.
timeout 120s sudo -n apt-get -o Acquire::Retries=1 update
timeout 120s sudo -n env DEBIAN_FRONTEND=noninteractive apt-get -o Acquire::Retries=1 install -y --no-install-recommends libpulse0
[[ "$(dpkg-query -W -f='${Status}' libpulse0)" == 'install ok installed' ]]
[[ -e /usr/lib/x86_64-linux-gnu/libpulse.so.0 ]]
# Approximate the official launcher's bundled library paths for a bounded ELF diagnostic.
# The actual emulator launcher version check below remains authoritative.
emulator_dir="$ANDROID_HOME/emulator"
qemu="$emulator_dir/qemu/linux-x86_64/qemu-system-x86_64"
[[ -x "$qemu" ]]
if dependencies="$(LD_LIBRARY_PATH="$emulator_dir/lib64:$emulator_dir/lib64/qt/lib:$emulator_dir/lib64/gles_swiftshader:$emulator_dir/lib64/vulkan" ldd "$qemu" 2>&1)"; then
  host_missing=0
  while IFS= read -r soname; do
    [[ -n "$soname" ]] || continue
    if [[ "$soname" != libpulse.so.0 ]] && [[ -n "$(find "$emulator_dir/lib64" -name "$soname" -print -quit)" ]]; then
      printf 'Bundled dependency; launcher resolution deferred: %s\n' "$soname"
    else
      printf 'Blocked: unresolved host library: %s\n' "$soname"
      host_missing=1
    fi
  done < <(awk '/=> not found/ && $1 ~ /^[A-Za-z0-9_.+-]+$/ {print $1}' <<<"$dependencies")
  (( host_missing == 0 )) || exit 4
else
  echo 'QEMU ldd diagnostic unavailable; verify actual launcher'
fi
"$emulator_bin" -version
export ANDROID_AVD_HOME="$RUNNER_TEMP/hypou-native-avd"
mkdir -m 700 "$ANDROID_AVD_HOME"
printf 'no\n' | "$avdmanager" create avd -n hypou_native_qa -k "$image" --device pixel_4 >/dev/null
"$adb_bin" start-server
[[ "$("$adb_bin" devices | awk 'NR>1&&NF {print $1}')" == '' ]]
"$emulator_bin" -avd hypou_native_qa -port 5556 -accel on -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -no-boot-anim -camera-back none -camera-front none >"$RUNNER_TEMP/hypou-emulator.log" 2>&1 &
pid=$!
export ANDROID_SERIAL=emulator-5556
stop() { "$adb_bin" -s "$ANDROID_SERIAL" emu kill >/dev/null 2>&1 || true; kill "$pid" 2>/dev/null || true; }
trap stop EXIT
timeout 150s "$adb_bin" -s "$ANDROID_SERIAL" wait-for-device
for i in {1..90}; do
  kill -0 "$pid" || { echo 'Emulator stopped before ready'; exit 3; }
  if [[ "$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop sys.boot_completed | tr -d '\r')" == '1' ]]; then break; fi
  sleep 3
done
[[ "$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
[[ "$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')" == 35 ]]
# Only the exact fresh disposable AVD above may receive display settings.
[[ "$ANDROID_SERIAL" == emulator-5556 ]]
[[ "$("$adb_bin" devices | awk 'NR>1&&NF {print $1" "$2}')" == 'emulator-5556 device' ]]
[[ "$("$adb_bin" -s "$ANDROID_SERIAL" emu avd name | tr -d '\r' | sed -n '1p')" == hypou_native_qa ]]
# Compose semantics do not prove that the physical display is awake. Retain
# real window-focus checks late in the suite; never simulate a focus event.
"$adb_bin" -s "$ANDROID_SERIAL" shell svc power stayon true
[[ "$("$adb_bin" -s "$ANDROID_SERIAL" shell settings get global stay_on_while_plugged_in | tr -d '\r')" == 15 ]]
"$adb_bin" -s "$ANDROID_SERIAL" shell settings --user current put system screen_off_timeout 1800000
[[ "$("$adb_bin" -s "$ANDROID_SERIAL" shell settings --user current get system screen_off_timeout | tr -d '\r')" == 1800000 ]]
battery="$("$adb_bin" -s "$ANDROID_SERIAL" shell dumpsys battery | tr -d '\r')"
powered=false
if grep -Eq '^[[:space:]]*(AC|USB|Wireless|Dock) powered: true$' <<<"$battery"; then powered=true; fi
printf 'Disposable AVD screen settings: stayOnMask=15 screenOffTimeoutMs=1800000 powered=%s\n' "$powered"
"$adb_bin" -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_WAKEUP
"$adb_bin" -s "$ANDROID_SERIAL" shell wm dismiss-keyguard
"$adb_bin" shell cmd connectivity airplane-mode enable
"$adb_bin" shell svc wifi disable
"$adb_bin" shell svc data disable
[[ "$("$adb_bin" shell settings get global airplane_mode_on | tr -d '\r')" == 1 ]]
for k in window_animation_scale transition_animation_scale animator_duration_scale; do "$adb_bin" shell settings put global "$k" 0; done
tasks=()
while read -r module; do
  tasks+=(":${module}:connectedDebugAndroidTest")
done < <(python3 -c 'import json; print("\n".join(json.load(open("qa/android/expected-instrumentation.json"))))')
(( ${#tasks[@]} >= 4 ))
# Continue independent module tasks after test failures, but retain both fail-closed results.
gradle_status=0
bash gradlew --continue --console=plain -Phypou.enableStaging=false -Phypou.stagingHost= -Phypou.stagingPublicKey= "${tasks[@]}" || gradle_status=$?
receipt_status=0
python3 qa/android/verify-instrumentation.py "$PWD" qa/android/expected-instrumentation.json "$RUNNER_TEMP/hypou-proof/instrumentation.json" --gradle-exit "$gradle_status" || receipt_status=$?
if (( gradle_status != 0 )); then exit "$gradle_status"; fi
exit "$receipt_status"
