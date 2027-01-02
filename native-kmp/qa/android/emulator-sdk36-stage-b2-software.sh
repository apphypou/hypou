#!/usr/bin/env bash
# One ordinary hosted software-off smoke, fresh owned emulator only, no sudo/ACL/apt.
set -euo pipefail
: "${ANDROID_HOME:?}" "${RUNNER_TEMP:?}" "${GITHUB_WORKSPACE:?}" "${HYPOU_SDK36_COHORT:?}"
cd "$GITHUB_WORKSPACE/native-kmp"
[[ "$HYPOU_SDK36_COHORT" == "api36-compact-gestural-f1-software" ]]
sdk=36
target_helper=qa/android/sdk36-stage-b2-software-runtime.py
# Read-only KVM metadata category and host library preflight; accelerator OFF
# is fixed even if the KVM node is accessible. No fallback, privilege or ACL.
python3 -I -B "$target_helper" host-preflight
cli="$ANDROID_HOME/cmdline-tools/latest/bin"
sdkmanager="$cli/sdkmanager"
avdmanager="$cli/avdmanager"
adb_bin="$ANDROID_HOME/platform-tools/adb"
emulator_bin="$ANDROID_HOME/emulator/emulator"
[[ -x "$sdkmanager" && -x "$avdmanager" && -x "$adb_bin" ]]
export PATH="$ANDROID_HOME/platform-tools:$cli:$PATH"
image="system-images;android-$sdk;google_apis;x86_64"
# No new SDK license acceptance; same bounded retry on exact official package.
sdk_install() { timeout --kill-after=15s 300s "$sdkmanager" --sdk_root="$ANDROID_HOME" 'emulator' "$image" </dev/null; }
if sdk_install; then
  :
else
  status=$?
  (( status < 124 )) || exit "$status"
  sleep 5
  sdk_install
fi
[[ -x "$emulator_bin" ]]
"$emulator_bin" -version
python3 -I -B "$target_helper" image

export ANDROID_AVD_HOME="$RUNNER_TEMP/hypou-native-avd"
mkdir -m 700 "$ANDROID_AVD_HOME"
printf 'no\n' | "$avdmanager" create avd -n hypou_native_qa -k "$image" --device pixel_4 >/dev/null
[[ -z "${ADB_SERVER_SOCKET:-}" && -z "${ANDROID_ADB_SERVER_ADDRESS:-}" && -z "${ANDROID_ADB_SERVER_PORT:-}" ]]
"$adb_bin" start-server
before="$("$adb_bin" devices | tr -d '\r')"
[[ "$before" == 'List of devices attached' ]]
boot_start=$SECONDS
# Reserve 10s for timeout/clock granularity; no new boot probe after deadline.
boot_deadline=$((boot_start+1190))
"$emulator_bin" -avd hypou_native_qa -port 5556 -accel off -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -no-boot-anim -camera-back none -camera-front none >"$RUNNER_TEMP/hypou-emulator.log" 2>&1 &
pid=$!
export ANDROID_SERIAL=emulator-5556
generation=''
target_args=()
boot_state=HOST_BIND_HELD
boot_elapsed=''
boot_written=false
record_boot() {
  local elapsed=${boot_elapsed:-$((SECONDS-boot_start))}
  python3 -I -B "$target_helper" boot-state "$boot_state" "$elapsed"
}
bind_generation() {
  local v
  v="$(timeout --kill-after=1s 5s python3 -I -B qa/android/sdk36-stage-b2-software-owner.py --bind "$pid" "$$" 2>/dev/null)" || return 1
  [[ "$v" =~ ^[1-9][0-9]{0,18}$ ]] || return 1
  generation="$v"
  target_args=("$adb_bin" "$ANDROID_SERIAL" "$pid" "$$" "$generation")
}
targeted_stop() {
  local previous=$? host=HOST_HELD cleanup=HELD_PROCESS i
  trap - EXIT
  set +e
  if [[ "$boot_written" != true ]]; then
    record_boot || true
  fi
  # If the launcher never became an exact owned process, no signals or device
  # commands. Whole disposable runner retirement remains external.
  if [[ -n "$generation" ]] || bind_generation; then
    if timeout --kill-after=2s 35s python3 -I -B "$target_helper" preowner "${target_args[@]}"; then
      timeout 10s "$adb_bin" -s "$ANDROID_SERIAL" emu kill >/dev/null 2>&1 || true
    fi
    host="$(timeout --kill-after=1s 5s python3 -I -B "$target_helper" host "${target_args[@]}" 2>/dev/null)" || host=HOST_HELD
    if [[ "$host" == HOST_EXACT ]]; then kill -TERM "$pid" 2>/dev/null || true; fi
    for i in {1..12}; do
      host="$(timeout --kill-after=1s 5s python3 -I -B "$target_helper" host "${target_args[@]}" 2>/dev/null)" || host=HOST_HELD
      [[ "$host" != HOST_ABSENT ]] || break
      sleep 1
    done
    if [[ "$host" == HOST_ABSENT ]]; then
      wait "$pid" 2>/dev/null || true
      cleanup="$(timeout --kill-after=1s 6s python3 -I -B "$target_helper" cleanup-list "${target_args[@]}" 2>/dev/null)" || cleanup=HELD_TRANSPORT
      case "$cleanup" in VERIFIED|HELD_PROCESS|HELD_DEVICE_LIST|HELD_TRANSPORT) ;; *) cleanup=HELD_TRANSPORT ;; esac
    fi
  fi
  if ! python3 -I -B "$target_helper" cleanup "$cleanup"; then cleanup=HELD_TRANSPORT; fi
  if [[ "$cleanup" != VERIFIED && "$previous" == 0 ]]; then previous=1; fi
  exit "$previous"
}
trap targeted_stop EXIT
# Android launcher may exec the engine after a brief start; only the exact
# existing process/parent/argv/generation proof allows further commands.
for i in {1..10}; do
  if bind_generation; then break; fi
  sleep 1
done
[[ -n "$generation" ]]
boot_state=DEVICE_BOOT_HELD
boot=''
# Every read-only boot probe is individually time-bounded and process bound.
# The real cold boot gets at most 1190s before no further probes are sent;
# cleanup is a separate exact owned operation. No result by expiry = HOLD.
bounded_boot_cmd() {
  local left=$((boot_deadline-SECONDS))
  (( left > 0 )) || return 124
  (( left <= 5 )) || left=5
  timeout --kill-after=1s "${left}s" "$@"
}
while (( SECONDS < boot_deadline )); do
  state="$(bounded_boot_cmd python3 -I -B "$target_helper" host "${target_args[@]}")" || {
    if (( SECONDS >= boot_deadline )); then boot_state=DEVICE_BOOT_TIMEOUT; fi
    exit 2
  }
  [[ "$state" == HOST_EXACT ]]
  devices="$(bounded_boot_cmd "$adb_bin" devices | tr -d '\r')" || {
    if (( SECONDS >= boot_deadline )); then boot_state=DEVICE_BOOT_TIMEOUT; fi
    exit 2
  }
  if [[ "$devices" == $'List of devices attached\nemulator-5556\tdevice' ]]; then
    boot="$(bounded_boot_cmd "$adb_bin" -s "$ANDROID_SERIAL" shell getprop sys.boot_completed | tr -d '\r')" || boot=''
    if [[ "$boot" == 1 ]] && (( SECONDS < boot_deadline )); then
      boot_elapsed=$((SECONDS-boot_start))
      break
    fi
  elif [[ "$devices" != $'List of devices attached\nemulator-5556\toffline' && "$devices" != 'List of devices attached' ]]; then
    exit 2
  fi
  left=$((boot_deadline-SECONDS))
  (( left > 0 )) || break
  (( left <= 3 )) || left=3
  sleep "$left"
done
if [[ "$boot" != 1 || -z "$boot_elapsed" ]]; then
  boot_state=DEVICE_BOOT_TIMEOUT
  exit 2
fi
# A completed prop is not enough: exact OFF-mode owned host + API36 guest.
timeout --kill-after=2s 35s python3 -I -B "$target_helper" preowner "${target_args[@]}"
boot_state=DEVICE_BOOT_OBSERVED
record_boot
boot_written=true
# All fixed guest mutations live in helper, each guarded by actual owner.
timeout --kill-after=2s 400s python3 -I -B "$target_helper" configure "${target_args[@]}"
timeout --kill-after=2s 35s python3 -I -B "$target_helper" owner "${target_args[@]}"
python3 -I -B "$target_helper" run "${target_args[@]}"
