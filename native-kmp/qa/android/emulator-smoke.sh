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
# One bounded second attempt only for the same exact official install request.
# Never remove installer/cache paths ourselves; sdkmanager owns its state.
# A forced timeout/kill is a HOLD, not a retry against a possibly active installer.
sdk_install() { timeout --kill-after=15s 300s "$sdkmanager" --sdk_root="$ANDROID_HOME" 'emulator' "$image" </dev/null; }
printf 'HYPOU_EMU_PREFLIGHT:sdk_install_attempt1:begin\n'
if sdk_install; then
  printf 'HYPOU_EMU_PREFLIGHT:sdk_install_attempt1:ok\n'
else
  sdk_status=$?
  printf 'HYPOU_EMU_PREFLIGHT:sdk_install_attempt1:failed:%s\n' "$sdk_status"
  if (( sdk_status >= 124 )); then exit "$sdk_status"; fi
  sleep 5
  printf 'HYPOU_EMU_PREFLIGHT:sdk_install_attempt2:begin\n'
  if sdk_install; then
    printf 'HYPOU_EMU_PREFLIGHT:sdk_install_attempt2:ok\n'
  else
    sdk_status=$?
    printf 'HYPOU_EMU_PREFLIGHT:sdk_install_attempt2:failed:%s\n' "$sdk_status"
    exit "$sdk_status"
  fi
fi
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
# Fixed, non-sensitive stage markers locate any fail-closed preflight gate.
begin_stage() { printf 'HYPOU_EMU_PREFLIGHT:%s:begin\n' "$1"; }
end_stage() { printf 'HYPOU_EMU_PREFLIGHT:%s:ok\n' "$1"; }
begin_stage local_adb
# Standard hosted local adb only. Never redirect a command to a connected
# physical device or a remote daemon. Preserve the runner's existing ACL.
[[ -z "${ADB_SERVER_SOCKET:-}" && -z "${ANDROID_ADB_SERVER_ADDRESS:-}" && -z "${ANDROID_ADB_SERVER_PORT:-}" ]]
"$adb_bin" start-server
end_stage local_adb
begin_stage empty_before_launch
before_devices="$("$adb_bin" devices | tr -d '\r' | awk 'NR>1&&NF {print $1" "$2}')"
[[ -z "$before_devices" ]]
end_stage empty_before_launch
begin_stage launch_owned_avd
"$emulator_bin" -avd hypou_native_qa -port 5556 -accel on -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -no-boot-anim -camera-back none -camera-front none >"$RUNNER_TEMP/hypou-emulator.log" 2>&1 &
pid=$!
export ANDROID_SERIAL=emulator-5556
# The emulator console may be unavailable even while the guest transport is
# healthy. Only use its old best-effort cleanup after exact ownership proof.
owned_device=false
focus_monitor_pid=''
stop_focus_monitor() {
  [[ -n "$focus_monitor_pid" ]] || return 0
  # GNU timeout owns this exact spawned process group, with an 8s
  # escalation budget. TERM asks the monitor to finalize its enum receipt.
  kill -TERM "$focus_monitor_pid" 2>/dev/null || true
  wait "$focus_monitor_pid" 2>/dev/null || true
  focus_monitor_pid=''
}
stop() {
  stop_focus_monitor
  if [[ "$owned_device" == true ]] && kill -0 "$pid" 2>/dev/null; then timeout 10s "$adb_bin" -s "$ANDROID_SERIAL" emu kill >/dev/null 2>&1 || true; fi
  kill "$pid" 2>/dev/null || true
}
trap stop EXIT
kill -0 "$pid"
end_stage launch_owned_avd
begin_stage adb_wait_for_device
timeout 150s "$adb_bin" -s "$ANDROID_SERIAL" wait-for-device
end_stage adb_wait_for_device
begin_stage boot_wait
boot=''
for i in {1..90}; do
  kill -0 "$pid" || { echo 'Emulator stopped before ready'; exit 3; }
  # A reboot during initialization may transiently drop the shell; keep the
  # original bounded polling behavior, never treat that as boot completion.
  if boot="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop sys.boot_completed | tr -d '\r')"; then
    if [[ "$boot" == 1 ]]; then break; fi
  else boot=''; fi
  sleep 3
done
[[ "$boot" == 1 ]]
end_stage boot_wait
begin_stage sdk35
sdk="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')"
[[ "$sdk" == 35 ]]
end_stage sdk35
begin_stage sole_owned_device
[[ "$ANDROID_SERIAL" == emulator-5556 ]]
kill -0 "$pid"
device_list="$("$adb_bin" devices | tr -d '\r' | awk 'NR>1&&NF {print $1" "$2}')"
[[ "$device_list" == 'emulator-5556 device' ]]
end_stage sole_owned_device
begin_stage guest_avd_identity
# Official Android adblib names the modern ro.boot property and legacy
# ro.kernel version. Both supplied values, if present, must agree exactly.
avd_boot="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop ro.boot.qemu.avd_name | tr -d '\r')"
avd_kernel="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop ro.kernel.qemu.avd_name | tr -d '\r')"
[[ -z "$avd_boot" || "$avd_boot" == hypou_native_qa ]]
[[ -z "$avd_kernel" || "$avd_kernel" == hypou_native_qa ]]
[[ "$avd_boot" == hypou_native_qa || "$avd_kernel" == hypou_native_qa ]]
qemu_boot="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop ro.boot.qemu | tr -d '\r')"
qemu_kernel="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')"
[[ -z "$qemu_boot" || "$qemu_boot" == 1 ]]
[[ -z "$qemu_kernel" || "$qemu_kernel" == 1 ]]
[[ "$qemu_boot" == 1 || "$qemu_kernel" == 1 ]]
kill -0 "$pid"
owned_device=true
end_stage guest_avd_identity
# Compose semantics do not prove that the physical display is awake. Retain
# real window-focus checks late in the suite; never simulate a focus event.
begin_stage stay_on_set
"$adb_bin" -s "$ANDROID_SERIAL" shell svc power stayon true
end_stage stay_on_set
begin_stage stay_on_readback
stay_on="$("$adb_bin" -s "$ANDROID_SERIAL" shell settings get global stay_on_while_plugged_in | tr -d '\r')"
if [[ "$stay_on" =~ ^[0-9]{1,3}$ ]]; then printf 'HYPOU_EMU_PREFLIGHT:stay_on_mask=%s\n' "$stay_on"; fi
[[ "$stay_on" == 15 ]]
end_stage stay_on_readback
begin_stage screen_timeout_set
"$adb_bin" -s "$ANDROID_SERIAL" shell settings --user current put system screen_off_timeout 1800000
end_stage screen_timeout_set
begin_stage screen_timeout_readback
screen_timeout="$("$adb_bin" -s "$ANDROID_SERIAL" shell settings --user current get system screen_off_timeout | tr -d '\r')"
if [[ "$screen_timeout" =~ ^[0-9]{1,10}$ ]]; then printf 'HYPOU_EMU_PREFLIGHT:screen_off_timeout_ms=%s\n' "$screen_timeout"; fi
[[ "$screen_timeout" == 1800000 ]]
end_stage screen_timeout_readback
begin_stage battery_diagnostic
battery="$("$adb_bin" -s "$ANDROID_SERIAL" shell dumpsys battery | tr -d '\r')"
powered=false
if grep -Eq '^[[:space:]]*(AC|USB|Wireless|Dock) powered: true$' <<<"$battery"; then powered=true; fi
printf 'Disposable AVD screen settings: stayOnMask=15 screenOffTimeoutMs=1800000 powered=%s\n' "$powered"
end_stage battery_diagnostic
begin_stage wake
"$adb_bin" -s "$ANDROID_SERIAL" shell input keyevent KEYCODE_WAKEUP
end_stage wake
begin_stage dismiss_keyguard
"$adb_bin" -s "$ANDROID_SERIAL" shell wm dismiss-keyguard
end_stage dismiss_keyguard
begin_stage airplane_mode
"$adb_bin" -s "$ANDROID_SERIAL" shell cmd connectivity airplane-mode enable
"$adb_bin" -s "$ANDROID_SERIAL" shell svc wifi disable
"$adb_bin" -s "$ANDROID_SERIAL" shell svc data disable
airplane="$("$adb_bin" -s "$ANDROID_SERIAL" shell settings get global airplane_mode_on | tr -d '\r')"
[[ "$airplane" == 1 ]]
end_stage airplane_mode
begin_stage animation_scales
for k in window_animation_scale transition_animation_scale animator_duration_scale; do "$adb_bin" -s "$ANDROID_SERIAL" shell settings put global "$k" 0; done
end_stage animation_scales
# Optional, read-only diagnostic from the exact owned AVD. The monitor never
# influences the ordinary test result; no raw window titles are emitted.
# It runs under a bounded process group and is stopped before AVD cleanup.
timeout --kill-after=8s 1100s python3 -I -B qa/android/focus-diagnostic/monitor.py "$adb_bin" "$ANDROID_SERIAL" "$RUNNER_TEMP/hypou-proof/focus-observations.json" &
focus_monitor_pid=$!
sleep 1
if ! kill -0 "$focus_monitor_pid" 2>/dev/null; then
  stop_focus_monitor
  echo 'Optional Explore focus observer unavailable; ordinary tests unchanged.'
fi
tasks=()
while read -r module; do
  tasks+=(":${module}:connectedDebugAndroidTest")
done < <(python3 -c 'import json; print("\n".join(json.load(open("qa/android/expected-instrumentation.json"))))')
(( ${#tasks[@]} >= 4 ))
# Continue independent module tasks after test failures, but retain both fail-closed results.
gradle_status=0
bash gradlew --continue --console=plain -Phypou.enableStaging=false -Phypou.stagingHost= -Phypou.stagingPublicKey= \
  '-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1' "${tasks[@]}" || gradle_status=$?
# Optional classification is separate from raw test/Gradle receipt and cannot
# turn a failure into a pass or suppress a passing test.
stop_focus_monitor
receipt_status=0
python3 qa/android/verify-instrumentation.py "$PWD" qa/android/expected-instrumentation.json "$RUNNER_TEMP/hypou-proof/instrumentation.json" --gradle-exit "$gradle_status" || receipt_status=$?
if (( gradle_status != 0 )); then exit "$gradle_status"; fi
exit "$receipt_status"
