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
comms_monitor_pid=''
comms_exit_monitor_pid=''
stop_comms_exit_monitor() {
  [[ -n "$comms_exit_monitor_pid" ]] || return 0
  kill -TERM "$comms_exit_monitor_pid" 2>/dev/null || true
  wait "$comms_exit_monitor_pid" 2>/dev/null || true
  comms_exit_monitor_pid=''
}
stop_comms_monitor() {
  [[ -n "$comms_monitor_pid" ]] || return 0
  kill -TERM "$comms_monitor_pid" 2>/dev/null || true
  wait "$comms_monitor_pid" 2>/dev/null || true
  comms_monitor_pid=''
}
stop_focus_monitor() {
  [[ -n "$focus_monitor_pid" ]] || return 0
  # GNU timeout owns this exact spawned process group, with an 8s
  # escalation budget. TERM asks the monitor to finalize its enum receipt.
  kill -TERM "$focus_monitor_pid" 2>/dev/null || true
  wait "$focus_monitor_pid" 2>/dev/null || true
  focus_monitor_pid=''
}
stop() {
  stop_comms_exit_monitor
  stop_comms_monitor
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
# API35 BatteryManager bits are AC=1 USB=2 Wireless=4 Dock=8. PowerManagerService
# uses isPowered(setting), not equality with the svc requested all-source mask.
# Require a current nonzero supported setting, actual charger bit intersection,
# and matching service state; a stale/mismatched observation is never success.
parse_powered_mask() {
  awk '
    BEGIN { bits["AC powered"]=1; bits["USB powered"]=2; bits["Wireless powered"]=4; bits["Dock powered"]=8 }
    /UPDATES STOPPED/ { bad=1 }
    /^[[:space:]]*(AC|USB|Wireless|Dock) powered:/ {
      sub(/^[[:space:]]*/, "")
      if ($0 !~ /^(AC|USB|Wireless|Dock) powered: (true|false)$/) { bad=1; next }
      split($0, fields, ": "); key=fields[1]
      if (++seen[key] != 1) bad=1
      if (fields[2]=="true") mask+=bits[key]
    }
    END { for (key in bits) if (seen[key]!=1) bad=1; if (bad) exit 1; print mask+0 }
  '
}
parse_stay_service() {
  awk '
    /^[[:space:]]*mStayOnWhilePluggedInSetting=/ {
      sub(/^[[:space:]]*mStayOnWhilePluggedInSetting=/, "")
      if (++settings!=1 || $0 !~ /^([1-9]|1[0-5])$/) bad=1; setting=$0
    }
    /^[[:space:]]*mStayOn=/ {
      sub(/^[[:space:]]*mStayOn=/, "")
      if (++effective!=1 || $0 !~ /^(true|false)$/) bad=1; on=$0
    }
    END { if (bad || settings!=1 || effective!=1) exit 1; print setting " " on }
  '
}
read_effective_stay_on() {
  local configured battery power source_bits service_state service_setting service_on
  configured="$(timeout --kill-after=1s 5s "$adb_bin" -s "$ANDROID_SERIAL" shell settings get global stay_on_while_plugged_in | tr -d '\r')" || return 1
  [[ "$configured" =~ ^([1-9]|1[0-5])$ ]] || return 1
  battery="$(timeout --kill-after=1s 5s "$adb_bin" -s "$ANDROID_SERIAL" shell dumpsys -t 3 battery | tr -d '\r' | head -c 32769)" || return 1
  [[ "${#battery}" -le 32768 ]] || return 1
  source_bits="$(parse_powered_mask <<<"$battery")" || return 1
  [[ "$source_bits" =~ ^([0-9]|1[0-5])$ ]] || return 1
  power="$(timeout --kill-after=1s 5s "$adb_bin" -s "$ANDROID_SERIAL" shell dumpsys -t 3 power | tr -d '\r' | head -c 262145)" || return 1
  [[ "${#power}" -le 262144 ]] || return 1
  service_state="$(parse_stay_service <<<"$power")" || return 1
  read -r service_setting service_on <<<"$service_state"
  printf 'HYPOU_EMU_PREFLIGHT:stay_on_mask=%s powered_mask=%s service_mask=%s service_stay_on=%s\n' "$configured" "$source_bits" "$service_setting" "$service_on"
  [[ "$configured" == "$service_setting" && "$service_on" == true ]] || return 1
  (( (configured & source_bits) != 0 )) || return 1
  stay_on="$configured"; powered_mask="$source_bits"
}
verify_effective_stay_on() {
  local attempt
  for attempt in 1 2 3 4; do
    if read_effective_stay_on; then return 0; fi
    printf 'HYPOU_EMU_PREFLIGHT:stay_on_effective_attempt=%s:hold\n' "$attempt"
    if (( attempt < 4 )); then sleep 1; fi
  done
  echo 'HOLD: no verified effective stay-on source on owned AVD'
  return 1
}
begin_stage stay_on_readback
verify_effective_stay_on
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
# Recheck after the exact screen-timeout setting/readback; do not infer charger
# state from svc success, and never change/simulate battery state.
verify_effective_stay_on
printf 'Disposable AVD screen settings: stayOnMask=%s poweredMask=%s screenOffTimeoutMs=1800000 effective=true\n' "$stay_on" "$powered_mask"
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
# Optional exact-run Comms marker observation. No broad logcat or process dump;
# a nonce is transmitted only as an instrumentation argument, never in receipts.
# If launch/identity cannot be established no marker arg is passed. Ordinary
# test tasks and their independent result never depend on the observer.
comms_diag_args=()
if comms_diag_nonce="$(python3 -I -B -c 'import secrets; print(secrets.token_hex(16))')" && [[ "$comms_diag_nonce" =~ ^[0-9a-f]{32}$ ]]; then
  HYPOU_COMMS_DIAGNOSTIC_NONCE="$comms_diag_nonce" timeout --kill-after=8s 1100s python3 -I -B qa/android/comms-diagnostic/monitor.py "$adb_bin" "$ANDROID_SERIAL" "$RUNNER_TEMP/hypou-proof/comms-observations.json" &
  comms_monitor_pid=$!
  sleep 1
  if kill -0 "$comms_monitor_pid" 2>/dev/null; then
    comms_diag_args+=("-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsDiagnostic=$comms_diag_nonce")
    # Dedicated identity+reason observer remains entirely in the owned guest;
    # only fixed enum/HOLD reaches this separate optional receipt.
    HYPOU_COMMS_DIAGNOSTIC_NONCE="$comms_diag_nonce" timeout --kill-after=8s 1100s python3 -I -B qa/android/comms-diagnostic/exit-monitor.py "$adb_bin" "$ANDROID_SERIAL" "$RUNNER_TEMP/hypou-proof/comms-exit-observations.json" &
    comms_exit_monitor_pid=$!
    sleep 1
    if kill -0 "$comms_exit_monitor_pid" 2>/dev/null; then
      comms_diag_args+=("-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsExitDiagnostic=1")
    else
      stop_comms_exit_monitor
      echo 'Optional Comms guest exit observer unavailable; ordinary tests unchanged.'
    fi
  else
    stop_comms_monitor
    echo 'Optional Comms diagnostic observer unavailable; ordinary tests unchanged.'
  fi
else
  echo 'Optional Comms diagnostic identity unavailable; ordinary tests unchanged.'
fi
unset comms_diag_nonce
# Observability-only ordering experiment: keep the complete exact module set,
# but execute Explore first in this same owned AVD / same Gradle invocation.
# This is not an assertion of isolation or a fix for the focus failure.
modules="$(python3 - <<'PY_ORDER'
import json
order=("feature-explore","androidApp","feature-account","feature-comms","feature-market")
inventory=json.load(open("qa/android/expected-instrumentation.json"))
if type(inventory) is not dict or len(inventory)!=len(order) or set(inventory)!=set(order):
    raise SystemExit("Unexpected instrumentation module inventory")
print("\n".join(order))
PY_ORDER
)"
tasks=()
while read -r module; do
  tasks+=(":${module}:connectedDebugAndroidTest")
done <<< "$modules"
(( ${#tasks[@]} == 5 ))
# Optional fresh-process experiment binds the already assembled test APK before
# Gradle. If the exact same bytes cannot be proved after the full gate, hold.
comms_isolation_sha=''
comms_isolation_generation=HELD_HOST_BIND_TRANSPORT
comms_isolation_apks=(feature-comms/build/outputs/apk/androidTest/debug/*.apk)
if [[ "${#comms_isolation_apks[@]}" == 1 && -f "${comms_isolation_apks[0]}" && ! -L "${comms_isolation_apks[0]}" ]]; then
  if comms_isolation_sum="$(sha256sum -- "${comms_isolation_apks[0]}")"; then
    comms_isolation_sha="${comms_isolation_sum%% *}"
  fi
fi
# Bind the owning host process generation before the mandatory run. Capture
# only an internal generation scalar or fixed hold; never log it or use it
# for the ordinary gate.
if [[ "$owned_device" == true && "$comms_isolation_sha" =~ ^[0-9a-f]{64}$ ]]; then
  comms_isolation_generation="$(timeout --kill-after=1s 5s python3 -I -B qa/android/comms-diagnostic/fresh-process.py --bind "$pid" "$$" 2>/dev/null)" || comms_isolation_generation=HELD_HOST_BIND_TRANSPORT
fi
# Continue independent module tasks after test failures, but retain both fail-closed results.
gradle_status=0
bash gradlew --continue --console=plain -Phypou.enableStaging=false -Phypou.stagingHost= -Phypou.stagingPublicKey= \
  '-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1' "${comms_diag_args[@]}" "${tasks[@]}" || gradle_status=$?
# Optional classification is separate from raw test/Gradle receipt and cannot
# turn a failure into a pass or suppress a passing test.
stop_comms_exit_monitor
stop_comms_monitor
stop_focus_monitor
receipt_status=0
python3 qa/android/verify-instrumentation.py "$PWD" qa/android/expected-instrumentation.json "$RUNNER_TEMP/hypou-proof/instrumentation.json" --gradle-exit "$gradle_status" || receipt_status=$?
# One diagnostic only, after the ordinary XML receipt is finalized. No second
# Gradle invocation, no mutation of original exit/receipt, no new runner.
if (( gradle_status != 0 && receipt_status != 0 && SECONDS < 900 )) && [[ "$owned_device" == true && "$comms_isolation_sha" =~ ^[0-9a-f]{64}$ ]]; then
  timeout --kill-after=5s 180s python3 -I -B qa/android/comms-diagnostic/fresh-process.py "$adb_bin" "$ANDROID_SERIAL" "$pid" "$$" "$comms_isolation_generation" "$comms_isolation_sha" "$RUNNER_TEMP/hypou-proof" >/dev/null 2>&1 || true
fi
if (( gradle_status != 0 )); then exit "$gradle_status"; fi
exit "$receipt_status"
