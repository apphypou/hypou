"""Optional guest-only Comms exit-reason observation on the existing owned API35 AVD.

The dedicated test APK tag is filtered and parsed entirely inside the guest.
PID, nonce-bound identity, kernel start ticks, package and raw exit history
are never transferred from the guest; only one fixed enum or HOLD is accepted.
A classified reason is an exact matching OS exit-history observation, not
proof of process disappearance or the cause of a failed test. ENOENT can be
visibility concealment; rapid unobserved PID reuse/uninstall can limit evidence.
"""
import json, os, re, signal, subprocess, sys, time
from pathlib import Path

GUEST = r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
nonce='__NONCE__'
emit() { printf 'EXIT=%s\n' "$1"; exit; }
# Exactly one nonce-bound emitter identity, only the dedicated test-only tag.
# All matching log records, PID, start ticks and package stay on this guest.
get_ready() {
    blob=$(logcat -d -b main -v threadtime HypouCommsExitDiag:I '*:S' | head -c 4097 && printf x) || return 2
    [ "$(printf '%s' "$blob" | wc -c)" -le 4097 ] || return 2
    case "$blob" in *x) ;; *) return 2;; esac
    blob=${blob%x}
    printf '%s' "$blob" | awk -v nonce="$nonce" '
      index($0,"HypouCommsExitDiag: v1:" nonce ":") {
          ++seen
          if (NF!=7 || $1 !~ /^[0-9]{2}-[0-9]{2}$/ ||
              $2 !~ /^[0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}$/ ||
              $3 !~ /^[1-9][0-9]{0,8}$/ || $4 !~ /^[1-9][0-9]{0,8}$/ ||
              $5!="I" || $6!="HypouCommsExitDiag:" || split($7,part,":")!=5 ||
              part[1]!="v1" || part[2]!=nonce ||
              (part[3]!="app.hypou.comms.kmp" && part[3]!="app.hypou.comms.kmp.test") ||
              part[4]!=$3 || part[4] !~ /^[1-9][0-9]{0,8}$/ ||
              part[5] !~ /^[1-9][0-9]{0,18}$/) {bad=1;next}
          answer=part[3] " " part[4] " " part[5]
      }
      END {
         if (bad || seen>1) exit 2
         if (seen==0) exit 1
         print answer
      }'
}
# The sentinel tracks command status and preserves every newline before it.
# No line-based grep acceptance of a multi-line or whitespace-padded scalar.
get_pid() {
    raw=$(pidof "$package" 2>/dev/null; rc=$?; printf '|%s' "$rc")
    [ "$(printf '%s' "$raw" | wc -c)" -le 32 ] || return 2
    printf '%s' "$raw" | awk '
      NR==1 && /^[1-9][0-9]{0,8}$/ {pid=$0;next}
      NR==2 && $0=="|0" {ok=1;next}
      NR==1 && $0=="|1" {empty=1;next}
      {bad=1}
      END {if (!bad && NR==1 && empty) exit 1; if (bad || NR!=2 || !ok || pid=="") exit 2; print pid}'
}
get_date() {
    raw=$(date '+%Y-%m-%d %H:%M:%S'; rc=$?; printf '|%s' "$rc")
    [ "$(printf '%s' "$raw" | wc -c)" -le 32 ] || return 2
    printf '%s' "$raw" | awk '
      NR==1 && /^[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}$/ {stamp=$0;next}
      NR==2 && $0=="|0" {ok=1;next}
      {bad=1}
      END {if (bad || NR!=2 || !ok || stamp=="") exit 2; print stamp}'
}
get_ticks() {
    # Exact process only; if shell cannot read it, fail closed.
    raw=$(head -c 4097 "/proc/$pid/stat"; rc=$?; printf '|%s' "$rc")
    [ "$(printf '%s' "$raw" | wc -c)" -le 4098 ] || return 2
    printf '%s' "$raw" | awk -v pid="$pid" '
      NR==1 {
         line=$0
         if (!sub("^" pid " \\(.*\\) ","",line)) {bad=1;next}
         n=split(line,fields," ")
         if (n<20 || fields[20] !~ /^[1-9][0-9]{0,18}$/) {bad=1;next}
         ticks=fields[20];next
      }
      NR==2 && $0=="|0" {ok=1;next}
      {bad=1}
      END {if (bad || NR!=2 || !ok || ticks=="") exit 2; print ticks}'
}
# Android15 Toybox stat uses lstat by default and perror_msg("'path'").
# Accept only exact C-locale ENOENT+exit1. Other errors, output or visible
# entries hold. Even ENOENT can reflect proc visibility restrictions; the
# final fixed reason is only a matching OS exit-history observation.
proc_not_visible() {
    raw=$(toybox stat -c '%F' "/proc/$pid" 2>&1; rc=$?; printf '|%s' "$rc")
    [ "$(printf '%s' "$raw" | wc -c)" -le 128 ] || return 2
    expected=$(printf "stat: '/proc/%s': No such file or directory\n|1" "$pid")
    [ "$raw" = "$expected" ]
}
ready=''
for i in $(seq 1 420); do
    ready=$(get_ready);rc=$?
    if [ "$rc" = 0 ]; then break; fi
    [ "$rc" = 1 ] || emit HELD_READY
    sleep 2
done
[ -n "$ready" ] || emit NO_READY
read -r package pid ticks <<EOF_READY
$ready
EOF_READY
[ "$package $pid $ticks" = "$ready" ] || emit HELD_READY
# Exact marker emitter PID equals both the payload PID and current exact
# target pidof, and its kernel start-generation must match the emitter.
current=$(get_pid); rc=$?
case "$rc" in
    0) ;;
    1) emit HELD_PID_INITIAL_ABSENT;;
    *) emit HELD_PID_INITIAL_AMBIGUOUS;;
esac
[ "$current" = "$pid" ] || emit HELD_PID_CHANGED
current_ticks=$(get_ticks) || emit HELD_START
[ "$current_ticks" = "$ticks" ] || emit HELD_START_CHANGED
start=$(get_date) || emit HELD_TIME
gone=false
for i in $(seq 1 180); do
    current=$(get_pid); rc=$?
    if [ "$rc" = 0 ]; then
        [ "$current" = "$pid" ] || emit HELD_PID_CHANGED
        current_ticks=$(get_ticks) || emit HELD_START
        [ "$current_ticks" = "$ticks" ] || emit HELD_START_CHANGED
    elif [ "$rc" = 1 ]; then
        # Current lookup must be exact ENOENT, not an access/error ambiguity.
        proc_not_visible || emit HELD_START
        gone=true; break
    else emit HELD_PID_POLL_AMBIGUOUS
    fi
    sleep 1
done
[ "$gone" = true ] || emit HELD_TIMEOUT
# Keep exact emitter proof and process disappearance across history sampling.
confirm_gone() {
    again=$(get_ready) || return 2
    [ "$again" = "$ready" ] || return 2
    current=$(get_pid);rc=$?
    [ "$rc" = 1 ] && proc_not_visible
}
confirm_gone || emit HELD_RECHECK
for retry in 1 2 3; do
    end=$(get_date) || emit HELD_TIME
    payload=$(dumpsys -t 1 activity exit-info "$package" | head -c 65537 && printf x) || emit HELD_DUMP
    [ "$(printf '%s' "$payload" | wc -c)" -le 65537 ] || emit HELD_OVERSIZE
    case "$payload" in *x) ;; *) emit HELD_DUMP;; esac
    payload=${payload%x}
    if printf '%s\n' "$payload" | grep -qiE 'DUMP TIMEOUT|dump failed|permission denial|^Error:|^\*\*\*'; then emit HELD_DUMP; fi
    reason=$(printf '%s\n' "$payload" | awk -v pkg="$package" -v pid="$pid" -v start="$start" -v end="$end" '
    BEGIN {
        label[0]="UNKNOWN"; label[1]="EXIT_SELF"; label[2]="SIGNALED"; label[3]="LOW_MEMORY";
        label[4]="APP CRASH(EXCEPTION)"; label[5]="APP CRASH(NATIVE)"; label[6]="ANR";
        label[7]="INITIALIZATION FAILURE"; label[8]="PERMISSION CHANGE"; label[9]="EXCESSIVE RESOURCE USAGE";
        label[10]="USER REQUESTED"; label[11]="USER STOPPED"; label[12]="DEPENDENCY DIED";
        label[13]="OTHER KILLS BY SYSTEM"; label[14]="FREEZER"; label[15]="STATE CHANGE"; label[16]="PACKAGE UPDATED";
        value[0]="HELD_UNKNOWN"; value[1]="EXIT_SELF"; value[2]="SIGNALED"; value[3]="LOW_MEMORY";
        value[4]="CRASH"; value[5]="CRASH_NATIVE"; value[6]="ANR";
        value[7]="INITIALIZATION_FAILURE"; value[8]="PERMISSION_CHANGE"; value[9]="EXCESSIVE_RESOURCE_USAGE";
        value[10]="USER_REQUESTED"; value[11]="USER_STOPPED"; value[12]="DEPENDENCY_DIED";
        value[13]="OTHER"; value[14]="FREEZER"; value[15]="PACKAGE_STATE_CHANGE"; value[16]="PACKAGE_UPDATED";
        if (end < start) hold("HELD_CLOCK")
    }
    function hold(kind) {if (!bad) held=kind; bad=1}
    function finish_record() {
        if (!record) return
        if (times!=1 || processes!=1) hold("HELD_RECORD")
        if (match_pid && time_in_range) {
            if (exact_process && valid_reason) {matches++; answer=value[reason]}
            else hold("HELD_MATCH_REASON")
        }
    }
    /^ACTIVITY MANAGER PROCESS EXIT INFO \(dumpsys activity exit-info\)$/ {if (++headers!=1) hold("HELD_HEADER");next}
    /^  package: / {if (++packages!=1 || $0!="  package: " pkg) hold("HELD_PACKAGE");next}
    /^        ApplicationExitInfo #[0-9]+:$/ {
        finish_record(); record=1; times=0; processes=0;
        match_pid=0; time_in_range=0; exact_process=0; valid_reason=0; next
    }
    # API35 ApplicationExitInfo.dump adds two spaces after the 8-space record prefix.
    /^          timestamp=/ {
        if (!record || ++times!=1 || NF!=7 ||
            $1 !~ /^timestamp=[0-9]{4}-[0-9]{2}-[0-9]{2}$/ ||
            $2 !~ /^[0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}$/ ||
            $3 !~ /^pid=[1-9][0-9]{0,8}$/) {hold("HELD_TIMESTAMP");next}
        stamp=substr($1,11) " " $2
        match_pid=(substr($3,5)==pid)
        # Whole-second lower bound strictly excludes the READY sample second.
        time_in_range=(stamp > start ".999" && stamp <= end ".999")
        next
    }
    /^          process=/ {
        if (!record || ++processes!=1 || $2 !~ /^reason=(0|[1-9]|1[0-6])$/) {hold("HELD_PROCESS");next}
        exact_process=($1=="process=" pkg); reason=substr($2,8)+0
        line=$0; sub(/^          process=[^ ]+ reason=[0-9]+ /,"",line)
        if (index(line,"(" label[reason] ") subreason=")==1 && line ~ / status=-?[0-9]+$/) valid_reason=1
        next
    }
    END {
        finish_record()
        if (bad) print held
        else if (headers!=1) print "HELD_HEADER"
        else if (packages>1) print "HELD_PACKAGE"
        else if (matches>1) print "HELD_MULTIPLE"
        else if (matches==1 && packages==1) print answer
        else print "HELD_NO_MATCH"
    }') || emit HELD_DUMP
    case "$reason" in
      HELD_NO_MATCH) [ "$retry" = 3 ] || { sleep 1; continue; }; emit HELD_NO_MATCH;;
      HELD_UNKNOWN|EXIT_SELF|SIGNALED|LOW_MEMORY|CRASH|CRASH_NATIVE|ANR|INITIALIZATION_FAILURE|PERMISSION_CHANGE|EXCESSIVE_RESOURCE_USAGE|USER_REQUESTED|USER_STOPPED|DEPENDENCY_DIED|OTHER|FREEZER|PACKAGE_STATE_CHANGE|PACKAGE_UPDATED) confirm_gone || emit HELD_RECHECK; emit "$reason";;
      HELD_HEADER|HELD_PACKAGE|HELD_RECORD|HELD_TIMESTAMP|HELD_PROCESS|HELD_MATCH_REASON|HELD_MULTIPLE|HELD_CLOCK) emit "$reason";;
      *) emit HELD_UNKNOWN_OUTPUT;;
    esac
done
emit HELD_NO_MATCH
"""
VALUES = frozenset("""EXIT_SELF SIGNALED LOW_MEMORY CRASH CRASH_NATIVE ANR
INITIALIZATION_FAILURE PERMISSION_CHANGE EXCESSIVE_RESOURCE_USAGE USER_REQUESTED
USER_STOPPED DEPENDENCY_DIED OTHER FREEZER PACKAGE_STATE_CHANGE PACKAGE_UPDATED
HELD_UNKNOWN HELD_HEADER HELD_PACKAGE HELD_RECORD HELD_TIMESTAMP HELD_PROCESS
HELD_MATCH_REASON HELD_MULTIPLE HELD_CLOCK HELD_UNKNOWN_OUTPUT
HELD_NO_MATCH HELD_READY NO_READY HELD_PID_INITIAL_ABSENT HELD_PID_INITIAL_AMBIGUOUS HELD_PID_POLL_AMBIGUOUS HELD_PID_CHANGED
HELD_START HELD_START_CHANGED HELD_TIME HELD_TIMEOUT HELD_DUMP HELD_OVERSIZE HELD_RECHECK""".split())

def guest_script(nonce):
    if not re.fullmatch(r"[0-9a-f]{32}", nonce):
        raise ValueError("Unexpected guest observer identity")
    return GUEST.replace("__NONCE__", nonce)

def classify(payload):
    match = re.fullmatch(rb"EXIT=([A-Z_]+)\r?\n", payload) if len(payload)<=64 else None
    value = match[1].decode("ascii") if match else ""
    return value if value in VALUES else "HELD_GUEST_OUTPUT"

def main():
    adb, serial, out = sys.argv[1:]
    if serial!="emulator-5556" or not Path(adb).is_absolute():
        raise SystemExit("Unexpected diagnostic transport")
    if any(os.environ.get(k) for k in ("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")):
        raise SystemExit("Unexpected diagnostic daemon")
    source=os.environ.get("GITHUB_SHA","")
    run=os.environ.get("GITHUB_RUN_ID","")
    attempt=os.environ.get("GITHUB_RUN_ATTEMPT","")
    if not re.fullmatch(r"[0-9a-f]{40}",source) or not re.fullmatch(r"[1-9][0-9]{0,20}",run) or attempt!="1":
        raise SystemExit("Unexpected diagnostic run identity")
    nonce=os.environ.pop("HYPOU_COMMS_DIAGNOSTIC_NONCE","")
    script=guest_script(nonce)
    out=Path(out)
    if out.exists() or out.is_symlink() or not out.parent.is_dir() or out.parent.is_symlink():
        raise SystemExit("Unexpected diagnostic path")
    stop=False
    def halt(signum, frame):
        nonlocal stop
        stop=True
    signal.signal(signal.SIGTERM,halt)
    signal.signal(signal.SIGINT,halt)
    reason="HELD_UNAVAILABLE"
    try:
        with subprocess.Popen([adb,"-s",serial,"shell",script],stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL) as p:
            try:
                deadline=time.monotonic()+1050
                while p.poll() is None and not stop and time.monotonic()<deadline:
                    time.sleep(.2)
                if p.poll() is not None:
                    payload=p.stdout.read(65)
                    reason=classify(payload) if p.returncode==0 else "HELD_UNAVAILABLE"
                else:
                    reason="HELD_WATCH_STOPPED" if stop else "HELD_TIMEOUT"
            finally:
                if p.poll() is None:
                    p.terminate()
                    try:
                        p.wait(2)
                    except subprocess.TimeoutExpired:
                        p.kill()
                        p.wait(2)
    except (OSError, subprocess.SubprocessError):
        reason="HELD_UNAVAILABLE"
    result={"schema":1,"scope":"optional-ordinary-comms-guest-exit-reason",
            "diagnosticOnly":True,"ordinaryGateValidated":False,"source":source,
            "runId":run,"runAttempt":attempt,"reason":reason}
    with out.open("x",encoding="utf-8") as f:
        json.dump(result,f,separators=(",",":"));f.write("\n")
    print("Comms guest exit reason:",reason)
    return 0 if reason in VALUES and not reason.startswith("HELD_") and reason!="NO_READY" else 1

if __name__=="__main__":raise SystemExit(main())
