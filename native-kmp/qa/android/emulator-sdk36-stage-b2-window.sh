#!/usr/bin/env bash
# One ordinary hosted matrix job, fresh owned emulator only, no sudo/ACL/apt.
set -euo pipefail
: "${ANDROID_HOME:?}" "${RUNNER_TEMP:?}" "${GITHUB_WORKSPACE:?}" "${HYPOU_SDK36_COHORT:?}"
cd "$GITHUB_WORKSPACE/native-kmp"
case "$HYPOU_SDK36_COHORT" in
  api35-compact-gestural-f1|api35-wide-gestural-f1) sdk=35 ;;
  api36-compact-gestural-f1|api36-compact-threebutton-f15|api36-wide-gestural-f15) sdk=36 ;;
  *) exit 2 ;;
esac
target_helper=qa/android/sdk36-stage-b2-window-runtime.py
# Do not broaden access if this ordinary runner lacks existing KVM permissions.
if [[ ! -c /dev/kvm || ! -r /dev/kvm || ! -w /dev/kvm ]]; then
  python3 -I -B "$target_helper" host-preflight KVM_UNAVAILABLE
  echo 'HOLD: ordinary KVM permission unavailable'; exit 2
fi
if [[ ! -e /usr/lib/x86_64-linux-gnu/libpulse.so.0 ]]; then
  python3 -I -B "$target_helper" host-preflight LIBRARY_UNAVAILABLE
  echo 'HOLD: ordinary emulator host library unavailable'; exit 2
fi
python3 -I -B "$target_helper" host-preflight KVM_AND_LIBRARY_READY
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
"$emulator_bin" -avd hypou_native_qa -port 5556 -accel on -no-window -no-audio -no-snapshot -gpu swiftshader_indirect -no-boot-anim -camera-back none -camera-front none >"$RUNNER_TEMP/hypou-emulator.log" 2>&1 &
pid=$!
export ANDROID_SERIAL=emulator-5556
generation=''
target_args=()
bind_generation() {
  local v
  v="$(timeout --kill-after=1s 5s python3 -I -B qa/android/comms-diagnostic/fresh-process.py --bind "$pid" "$$" 2>/dev/null)" || return 1
  [[ "$v" =~ ^[1-9][0-9]{0,18}$ ]] || return 1
  generation="$v"
  target_args=("$adb_bin" "$ANDROID_SERIAL" "$pid" "$$" "$generation")
}
targeted_stop() {
  local previous=$? host=HOST_HELD cleanup=HELD_PROCESS i
  trap - EXIT
  set +e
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
timeout 150s "$adb_bin" -s "$ANDROID_SERIAL" wait-for-device
boot=''
for i in {1..90}; do
  state="$(timeout --kill-after=1s 5s python3 -I -B "$target_helper" host "${target_args[@]}")"
  [[ "$state" == HOST_EXACT ]]
  devices="$("$adb_bin" devices | tr -d '\r')"
  if [[ "$devices" == $'List of devices attached\nemulator-5556\tdevice' ]]; then
    boot="$("$adb_bin" -s "$ANDROID_SERIAL" shell getprop sys.boot_completed | tr -d '\r')" || boot=''
    [[ "$boot" != 1 ]] || break
  elif [[ "$devices" != $'List of devices attached\nemulator-5556\toffline' && "$devices" != 'List of devices attached' ]]; then
    exit 2
  fi
  sleep 3
done
[[ "$boot" == 1 ]]
timeout --kill-after=2s 35s python3 -I -B "$target_helper" preowner "${target_args[@]}"
# All fixed guest mutations live in helper, each guarded by actual owner.
timeout --kill-after=2s 400s python3 -I -B "$target_helper" configure "${target_args[@]}"
timeout --kill-after=2s 35s python3 -I -B "$target_helper" owner "${target_args[@]}"
python3 -I -B "$target_helper" run "${target_args[@]}"
