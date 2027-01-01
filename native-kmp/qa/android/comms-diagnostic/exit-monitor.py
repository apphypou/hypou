"""Optional guest-only Comms exit-reason observation on the existing owned API35 AVD.

The dedicated test APK tag is filtered and parsed entirely inside the guest.
PID, nonce-bound identity, kernel start ticks, package and raw exit history
are never transferred from the guest; only one fixed enum or HOLD is accepted.
A classified reason is an exact matching OS exit-history observation, not
proof of process disappearance or the cause of a failed test. ENOENT can be
visibility concealment; rapid unobserved PID reuse/uninstall can limit evidence.
"""
import json, os, re, shlex, signal, subprocess, sys, time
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
# Native-detail attribution is optional and only supports a verified UTC sample.
native_zone=$(date '+%z') || native_zone=''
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
# Only an already accepted owned native-crash receipt reaches this reader.
# No raw capture is retained, sent over ADB, or written anywhere: the bounded
# logcat stream is consumed by guest awk; only a fixed enum reaches stdout.
# Extract only the already matched internal EXIT timestamp. Do not use a
# wildcard shell trim: the literal separator is part of the exact grammar.
# Never normalize or accept a malformed scalar, never emit it to the host.
extract_native_stamp() {
    printf '%s\n' "$1" | awk '
      NR==1 && /^CRASH_NATIVE[|][0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}$/ {
          line=$0;sub(/^CRASH_NATIVE[|]/,"",line);answer=line;ok=1;next
      }
      {bad=1}
      END {if(!bad && NR==1 && ok) print answer;else exit 1}'
}
observe_native() {
    [ "$native_zone" = "+0000" ] && [ "$(date '+%z')" = "+0000" ] || { printf 'NATIVE=HELD|REJECTION=CLOCK_HELD\n'; return; }
    confirm_gone || { printf 'NATIVE=HELD|REJECTION=OWNER_HELD\n'; return; }
    # Pipefail + timeout + cap + final sentinel: truncated, incomplete,
    # unsupported or nonzero captures never produce evidence.
    category=$(
        (
            toybox timeout -k 1 3 logcat -d -b crash -v threadtime -v year DEBUG:F '*:S' |
                head -c 131073
            rc=$?
            [ "$rc" = 0 ] || exit 1
            printf '__END_NATIVE_CAPTURE_V1__\n'
        ) | awk -v reason=CRASH_NATIVE -v complete=1 -v zone="$native_zone" \
            -v owner="$package" -v victim="$pid" -v start="$start.999" \
            -v end="$end.999" -v exitstamp="$native_stamp" __NATIVE_AWK__
    ) || category='NATIVE=HELD|REJECTION=CAPTURE_HELD'
    # Sticky prior denial; subsequent checks cannot promote or erase it.
    post=''
    if ! confirm_gone; then post=OWNER_HELD
    elif [ "$(date '+%z')" != "+0000" ]; then post=CLOCK_HELD
    fi
    if [ -n "$post" ]; then
        case "$category" in
          'NATIVE=HELD|REJECTION='*) ;;
          *) category="NATIVE=HELD|REJECTION=$post";;
        esac
    fi
    # Independent final egress grammar. Reject even one extra line/value.
    fixed=$(printf '%s\n' "$category" | awk '
        NR==1 && /^NATIVE=(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE)\|REJECTION=NONE$/ {a=$0}
        NR==1 && /^NATIVE=HELD\|REJECTION=(CLOCK_HELD|OWNER_HELD|CAPTURE_HELD|INPUT_GATE_HELD|RECORD_LIMIT_HELD|RECORD_BOUNDARY_HELD|PREFIX_HELD|RECORD_IDENTITY_HELD|UNSUPPORTED_HELD|UNSUPPORTED_SIGNAL_PAIR_HELD|UNSUPPORTED_SIGNAL_GRAMMAR_HELD|UNSUPPORTED_RECORD_LINE_HELD|INCOMPLETE_HELD|OUTPUT_HELD)$/ {a=$0}
        NR==1 && /^NATIVE=HELD\|REJECTION=RECORD_TIME_HELD\|TIME=(TIME_WATCH_REVERSED|TIME_WATCH_SPAN|TIME_EXIT_WINDOW|TIME_HEADER_BEFORE_READY|TIME_HEADER_AFTER_END|TIME_LINE_ORDER|TIME_LINE_AFTER_END|TIME_STAMP_GRAMMAR|TIME_STAMP_BEFORE_READY|TIME_STAMP_AFTER_HEADER|TIME_STAMP_HEADER_SPAN|TIME_STAMP_AFTER_EXIT|TIME_STAMP_EXIT_SPAN|TIME_HEADER_AFTER_EXIT)$/ {a=$0}
        NR==1 && /^NATIVE=HELD\|REJECTION=RECORD_TIME_HELD\|TIME=TIME_SCALAR_GRAMMAR\|SCALAR=(START_FORMAT|START_YEAR|START_MONTH|START_CLOCK|START_DAY|END_FORMAT|END_YEAR|END_MONTH|END_CLOCK|END_DAY|EXIT_FORMAT|EXIT_YEAR|EXIT_MONTH|EXIT_CLOCK|EXIT_DAY)$/ {a=$0}
        NR==1 && /^NATIVE=HELD\|REJECTION=FRAME_SEQUENCE_HELD\|FRAME=(FRAME_COUNT_STAGE|FRAME_COUNT_FORMAT|FRAME_COUNT_CAP|FRAME_BACKTRACE_STAGE|FRAME_ROW_STATE_OR_EXCESS|FRAME_ROW_FORMAT|FRAME_ROW_ORDINAL|FRAME_PC_WIDTH)$/ {a=$0}
        END {if(NR==1 && a!="") print a; else print "NATIVE=HELD|REJECTION=OUTPUT_HELD"}') || fixed='NATIVE=HELD|REJECTION=OUTPUT_HELD'
    printf '%s\n' "$fixed"
}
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
            if (exact_process && valid_reason) {matches++; answer=value[reason]; answer_stamp=stamp}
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
        else if (matches==1 && packages==1) {
            if (answer=="CRASH_NATIVE") print answer "|" answer_stamp
            else print answer
        }
        else print "HELD_NO_MATCH"
    }') || emit HELD_DUMP
    case "$reason" in
      CRASH_NATIVE\|*)
          confirm_gone || emit HELD_RECHECK
          # Existing EXIT classification is independent of optional detail.
          printf 'EXIT=CRASH_NATIVE\n'
          native_stamp=$(extract_native_stamp "$reason") || {
              printf 'NATIVE=HELD|REJECTION=RECORD_TIME_HELD|TIME=TIME_SCALAR_GRAMMAR|SCALAR=EXIT_FORMAT\n'
              exit 0
          }
          observe_native
          exit 0;;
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

NATIVE_AWK = r"""# Pure checker: consumes bounded, complete guest-local DEBUG:F capture on stdin only.
# Inputs are fixed monitor-derived private scalars. Outputs never include input text.
function fail(kind,detail){if(!bad){rejection=kind;if(kind=="FRAME_SEQUENCE_HELD") frame_detail=detail;else time_detail=detail};bad=1}
function leap(y){return y%4==0 && (y%100!=0 || y%400==0)}
function ms(s, y,m,d,h,n,c,k,i,t,z){
    ms_error=""
    if(s !~ /^[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}$/){ms_error="FORMAT";return -1}
    y=substr(s,1,4)+0;m=substr(s,6,2)+0;d=substr(s,9,2)+0
    h=substr(s,12,2)+0;n=substr(s,15,2)+0;c=substr(s,18,2)+0;k=substr(s,21,3)+0
    if(y<2020 || y>2099){ms_error="YEAR";return -1}
    if(m<1 || m>12){ms_error="MONTH";return -1}
    if(h>23 || n>59 || c>59){ms_error="CLOCK";return -1}
    z=month[m]+(m==2 && leap(y)); if(d<1 || d>z){ms_error="DAY";return -1}
    t=0;for(i=2020;i<y;i++) t+=365+leap(i)
    for(i=1;i<m;i++) t+=month[i]+(i==2 && leap(y))
    return (((t+d-1)*24+h)*60+n)*60000+c*1000+k
}
function cat(path){
    if(path ~ /^\/apex\/com\.android\.art\/lib(64)?\/libart\.so$/) return "ART"
    if(path ~ /^\/apex\/com\.android\.runtime\/lib(64)?\/bionic\/libc\.so$/) return "LIBC"
    if(path ~ /^\/system\/lib(64)?\/libhwui\.so$/) return "HWUI"
    if(path ~ /^\/system\/lib(64)?\/libskia\.so$/) return "SKIA"
    if(path ~ /^\/system\/lib(64)?\/lib(EGL|GLESv1_CM|GLESv2|GLESv3)\.so$/) return "GRAPHICS"
    if(path ~ /^\/system\/lib(64)?\/libandroid_runtime\.so$/) return "ANDROID_RUNTIME"
    return "OTHER"
}
BEGIN{
    month[1]=31;month[2]=28;month[3]=31;month[4]=30;month[5]=31;month[6]=30
    month[7]=31;month[8]=31;month[9]=30;month[10]=31;month[11]=30;month[12]=31
    if(reason!="CRASH_NATIVE" || complete!="1" || zone!="+0000" ||
       (owner!="app.hypou.comms.kmp" && owner!="app.hypou.comms.kmp.test") ||
       victim !~ /^[1-9][0-9]{0,8}$/) fail("INPUT_GATE_HELD")
    startms=ms(start);start_error=ms_error
    endms=ms(end);end_error=ms_error
    exitms=ms(exitstamp);exit_error=ms_error
    # Keep exact old scalar failure ordering and sticky no-detail rejection.
    if(startms<0 || endms<0 || exitms<0){
        if(!bad){
            if(startms<0) scalar_detail="START_" start_error
            else if(endms<0) scalar_detail="END_" end_error
            else scalar_detail="EXIT_" exit_error
        }
        fail("RECORD_TIME_HELD","TIME_SCALAR_GRAMMAR")
    }
    else if(endms<startms) fail("RECORD_TIME_HELD","TIME_WATCH_REVERSED")
    else if(endms-startms>181000) fail("RECORD_TIME_HELD","TIME_WATCH_SPAN")
    else if(exitms<=startms || exitms>endms) fail("RECORD_TIME_HELD","TIME_EXIT_WINDOW")
    delim="*** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***"
    f[1]="NONE";f[2]="NONE";f[3]="NONE"
}
{
    if($0=="__END_NATIVE_CAPTURE_V1__"){if(++sentinel!=1) fail("RECORD_BOUNDARY_HELD");next}
    if(sentinel){fail("RECORD_BOUNDARY_HELD");next}
    bytes+=length($0)+1
    if(bytes>131072 || length($0)>4096 || NR>8192 || $0 ~ /[[:cntrl:]]/){fail("RECORD_LIMIT_HELD");next}
    if(bad) next
    if($0=="--------- beginning of crash"){if(header || ++begins>1) fail("RECORD_BOUNDARY_HELD");next}
    if(NF<6 || $3 !~ /^[1-9][0-9]{0,8}$/ || $4 !~ /^[1-9][0-9]{0,8}$/ || $5!="F"){fail("PREFIX_HELD");next}
    tm=ms($1 " " $2);if(tm<0){fail("PREFIX_HELD");next}
    msg=$0
    # Preserve exact debuggerd message leading whitespace after the normal log formatter's ": ".
    if(!sub(/^[0-9-]+ [0-9:.]+ +[0-9]+ +[0-9]+ F DEBUG(   )?: /,"",msg)){fail("PREFIX_HELD");next}
    if(msg==delim){
        if(++header!=1){fail("RECORD_BOUNDARY_HELD");next}
        if(tm<=startms){fail("RECORD_TIME_HELD","TIME_HEADER_BEFORE_READY");next}
        if(tm>endms){fail("RECORD_TIME_HELD","TIME_HEADER_AFTER_END");next}
        dumper=$3 ":" $4;first=tm;last=tm;next
    }
    if(header!=1){fail("RECORD_BOUNDARY_HELD");next}
    if($3 ":" $4 != dumper){fail("RECORD_IDENTITY_HELD");next}
    if(tm<last){fail("RECORD_TIME_HELD","TIME_LINE_ORDER");next}
    if(tm>endms){fail("RECORD_TIME_HELD","TIME_LINE_AFTER_END");next}
    last=tm
    if(msg ~ /^Timestamp: /){
        if(++timestamps!=1 || stage!=0){fail("RECORD_BOUNDARY_HELD");next}
        stamp=substr(msg,12)
        if(stamp !~ /^[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{9}\+0000$/){fail("RECORD_TIME_HELD","TIME_STAMP_GRAMMAR");next}
        crashms=ms(substr(stamp,1,23))
        if(crashms<0){fail("RECORD_TIME_HELD","TIME_STAMP_GRAMMAR");next}
        if(crashms<=startms){fail("RECORD_TIME_HELD","TIME_STAMP_BEFORE_READY");next}
        if(crashms>first){fail("RECORD_TIME_HELD","TIME_STAMP_AFTER_HEADER");next}
        if(first-crashms>15000){fail("RECORD_TIME_HELD","TIME_STAMP_HEADER_SPAN");next}
        if(crashms>exitms){fail("RECORD_TIME_HELD","TIME_STAMP_AFTER_EXIT");next}
        if(exitms-crashms>15000){fail("RECORD_TIME_HELD","TIME_STAMP_EXIT_SPAN");next}
        next
    }
    if(msg ~ /^Cmdline: /){
        if(timestamps!=1 || stage!=0 || msg!="Cmdline: " owner){fail("RECORD_IDENTITY_HELD");next}
        stage=1;next
    }
    if(msg ~ /^pid: /){
        if(stage!=1 || msg !~ /^pid: [1-9][0-9]{0,8}, tid: [1-9][0-9]{0,8}, name: .{1,64}  >>> [a-z.]+ <<<$/ ||
            index(msg,"pid: " victim ", tid: ")!=1 || substr(msg,length(msg)-length(owner)-9)!="  >>> " owner " <<<"){
            fail("RECORD_IDENTITY_HELD");next
        }
        stage=2;next
    }
    if(msg ~ /^signal /){
        if(stage!=2){fail("RECORD_BOUNDARY_HELD");next}
        n=split(msg,a," ")
        # Numeric/name pair allowlist. Unknown valid signals produce no-detail.
        if(a[2]=="6" && a[3]=="(SIGABRT),") sig="ABRT"
        else if(a[2]=="7" && a[3]=="(SIGBUS),") sig="BUS"
        else if(a[2]=="11" && a[3]=="(SIGSEGV),") sig="SEGV"
        else if(a[2]=="4" && a[3]=="(SIGILL),") sig="ILL"
        else if(a[2]=="8" && a[3]=="(SIGFPE),") sig="FPE"
        else {fail("UNSUPPORTED_SIGNAL_PAIR_HELD");next}
        if(msg !~ /^signal [0-9]+ \([A-Z0-9_]+\), code -?[0-9]+ \([A-Z0-9_]+\), fault addr (0x[0-9a-f]+|--------)$/){fail("UNSUPPORTED_SIGNAL_GRAMMAR_HELD");next}
        # Do not expose sender, arbitrary code labels or fault address.
        code="OTHER"
        if(sig=="SEGV" && a[5]=="1" && a[6]=="(SEGV_MAPERR),") code="MAPERR"
        if(sig=="SEGV" && a[5]=="2" && a[6]=="(SEGV_ACCERR),") code="ACCERR"
        stage=3;next
    }
    if(msg ~ /^[0-9]+ total frames$/){
        if(stage!=3){fail("FRAME_SEQUENCE_HELD","FRAME_COUNT_STAGE");next}
        if(msg !~ /^[1-9][0-9]{0,2} total frames$/){fail("FRAME_SEQUENCE_HELD","FRAME_COUNT_FORMAT");next}
        total=msg+0;if(total>256){fail("FRAME_SEQUENCE_HELD","FRAME_COUNT_CAP");next};stage=4;next
    }
    if(msg=="backtrace:"){if(stage!=4){fail("FRAME_SEQUENCE_HELD","FRAME_BACKTRACE_STAGE");next};stage=5;next}
    if(msg ~ /^      #[0-9]+ pc /){
        if(stage!=5 || frames>=total){fail("FRAME_SEQUENCE_HELD","FRAME_ROW_STATE_OR_EXCESS");next}
        if(msg !~ /^      #[0-9]{2,3} pc [0-9a-f]{8,16}  [^ ]+($| .*)/){fail("FRAME_SEQUENCE_HELD","FRAME_ROW_FORMAT");next}
        n=split(msg,a," "); # Standard AWK strips leading whitespace with FS=" ".
        if(a[1]!="#" sprintf("%02d",frames)){fail("FRAME_SEQUENCE_HELD","FRAME_ROW_ORDINAL");next}
        if(length(a[3])!=8 && length(a[3])!=16){fail("FRAME_SEQUENCE_HELD","FRAME_PC_WIDTH");next}
        frames++;if(frames<=3) f[frames]=cat(a[4])
        if(frames==total)stage=6
        next
    }
    # Strict supported benign header/register grammar. Every unsupported extra
    # line (including abort/cause/free-text/tombstone secondary backtrace) holds.
    if(stage==0 && msg ~ /^(Build fingerprint: '[^']{1,256}'|Revision: '[0-9a-zA-Z_.-]{1,32}'|ABI: '(arm|arm64|x86|x86_64|riscv64)'|Process uptime: [0-9]+s|Page size: [0-9]+ bytes)$/) next
    if(stage==2 && msg ~ /^uid: [0-9]+$/) next
    if(stage==3 && msg ~ /^    [a-z][a-z0-9]* +[0-9a-f]+( +[a-z][a-z0-9]* +[0-9a-f]+)*$/) next
    if(msg=="" && (stage==3 || stage==6)) next
    fail("UNSUPPORTED_RECORD_LINE_HELD")
}
END{
    if(!bad && sentinel!=1) fail("RECORD_BOUNDARY_HELD")
    if(!bad && (header!=1 || timestamps!=1 || stage!=6 || frames!=total || !sig || !code)) fail("INCOMPLETE_HELD")
    if(!bad && first>exitms) fail("RECORD_TIME_HELD","TIME_HEADER_AFTER_EXIT")
    if(bad){
        if(rejection=="RECORD_TIME_HELD" && time_detail=="TIME_SCALAR_GRAMMAR") print "NATIVE=HELD|REJECTION=RECORD_TIME_HELD|TIME=" time_detail "|SCALAR=" scalar_detail
        else if(rejection=="RECORD_TIME_HELD") print "NATIVE=HELD|REJECTION=RECORD_TIME_HELD|TIME=" time_detail
        else if(rejection=="FRAME_SEQUENCE_HELD") print "NATIVE=HELD|REJECTION=FRAME_SEQUENCE_HELD|FRAME=" frame_detail
        else print "NATIVE=HELD|REJECTION=" rejection
    }
    else print "NATIVE=" sig ":" code ":" f[1] ":" f[2] ":" f[3] "|REJECTION=NONE"
}
"""

HELD = "NATIVE=HELD"
def classify_native(value: bytes, exact_current_exit: str) -> str:
    if exact_current_exit != "CRASH_NATIVE" or type(value) is not bytes or len(value)>96:
        return HELD
    m=re.fullmatch(rb"NATIVE=(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE)\r?\n",value)
    if not m or (m[1]!=b"SEGV" and m[2]!=b"OTHER") or (m[4]==b"NONE" and m[5]!=b"NONE"):
        return HELD
    return "NATIVE="+":".join(k.decode("ascii") for k in m.groups())


def guest_script(nonce):
    if not re.fullmatch(r"[0-9a-f]{32}", nonce):
        raise ValueError("Unexpected guest observer identity")
    return GUEST.replace("__NONCE__", nonce).replace("__NATIVE_AWK__", shlex.quote(NATIVE_AWK))

def classify(payload):
    match = re.fullmatch(rb"EXIT=([A-Z_]+)\r?\n", payload) if len(payload)<=64 else None
    value = match[1].decode("ascii") if match else ""
    return value if value in VALUES else "HELD_GUEST_OUTPUT"

REJECTIONS=frozenset("""CLOCK_HELD OWNER_HELD CAPTURE_HELD INPUT_GATE_HELD RECORD_LIMIT_HELD
RECORD_BOUNDARY_HELD PREFIX_HELD RECORD_TIME_HELD RECORD_IDENTITY_HELD FRAME_SEQUENCE_HELD
UNSUPPORTED_HELD UNSUPPORTED_SIGNAL_PAIR_HELD UNSUPPORTED_SIGNAL_GRAMMAR_HELD UNSUPPORTED_RECORD_LINE_HELD INCOMPLETE_HELD OUTPUT_HELD""".split())

TIME_REJECTIONS=frozenset("""TIME_SCALAR_GRAMMAR TIME_WATCH_REVERSED TIME_WATCH_SPAN TIME_EXIT_WINDOW TIME_HEADER_BEFORE_READY TIME_HEADER_AFTER_END TIME_LINE_ORDER TIME_LINE_AFTER_END TIME_STAMP_GRAMMAR TIME_STAMP_BEFORE_READY TIME_STAMP_AFTER_HEADER TIME_STAMP_HEADER_SPAN TIME_STAMP_AFTER_EXIT TIME_STAMP_EXIT_SPAN TIME_HEADER_AFTER_EXIT""".split())

SCALAR_REJECTIONS=frozenset("""START_FORMAT START_YEAR START_MONTH START_CLOCK START_DAY END_FORMAT END_YEAR END_MONTH END_CLOCK END_DAY EXIT_FORMAT EXIT_YEAR EXIT_MONTH EXIT_CLOCK EXIT_DAY""".split())

FRAME_REJECTIONS=frozenset("""FRAME_COUNT_STAGE FRAME_COUNT_FORMAT FRAME_COUNT_CAP FRAME_BACKTRACE_STAGE FRAME_ROW_STATE_OR_EXCESS FRAME_ROW_FORMAT FRAME_ROW_ORDINAL FRAME_PC_WIDTH""".split())

def classify_observations(payload):
    # Preserve independent EXIT, native tuple and existing rejection details.
    # Only FRAME_SEQUENCE_HELD may carry one fixed frame-check subcategory.
    if type(payload) is not bytes or len(payload)>160:
        return "HELD_GUEST_OUTPUT", HELD, "OUTPUT_HELD", "NONE", "NONE", "NONE"
    lines=payload.splitlines(keepends=True)
    if len(lines)==1:
        return classify(payload), HELD, "INCOMPLETE_HELD", "NONE", "NONE", "NONE"
    if len(lines)!=2 or classify(lines[0])!="CRASH_NATIVE":
        return "HELD_GUEST_OUTPUT", HELD, "OUTPUT_HELD", "NONE", "NONE", "NONE"
    m=re.fullmatch(rb"([A-Z_= :]+)\|REJECTION=([A-Z_]+)(?:\|TIME=([A-Z_]+))?(?:\|SCALAR=([A-Z_]+))?(?:\|FRAME=([A-Z_]+))?\r?\n",lines[1])
    if not m:
        return "CRASH_NATIVE", HELD, "OUTPUT_HELD", "NONE", "NONE", "NONE"
    raw=m[1]+b"\n"
    rejection=m[2].decode("ascii")
    detail=m[3].decode("ascii") if m[3] else None
    scalar=m[4].decode("ascii") if m[4] else None
    frame=m[5].decode("ascii") if m[5] else None
    native=classify_native(raw,"CRASH_NATIVE")
    if raw==b"NATIVE=HELD\n" and rejection in REJECTIONS:
        if rejection=="RECORD_TIME_HELD" and detail in TIME_REJECTIONS and frame is None:
            if detail=="TIME_SCALAR_GRAMMAR" and scalar in SCALAR_REJECTIONS:
                return "CRASH_NATIVE", HELD, rejection, detail, scalar, "NONE"
            if detail!="TIME_SCALAR_GRAMMAR" and scalar is None:
                return "CRASH_NATIVE", HELD, rejection, detail, "NONE", "NONE"
        if rejection=="FRAME_SEQUENCE_HELD" and detail is None and scalar is None and frame in FRAME_REJECTIONS:
            return "CRASH_NATIVE", HELD, rejection, "NONE", "NONE", frame
        if rejection not in ("RECORD_TIME_HELD","FRAME_SEQUENCE_HELD") and detail is None and scalar is None and frame is None:
            return "CRASH_NATIVE", HELD, rejection, "NONE", "NONE", "NONE"
    if native!=HELD and rejection=="NONE" and detail is None and scalar is None and frame is None:
        return "CRASH_NATIVE", native, "NONE", "NONE", "NONE", "NONE"
    return "CRASH_NATIVE", HELD, "OUTPUT_HELD", "NONE", "NONE", "NONE"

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
    native=HELD
    rejection="INCOMPLETE_HELD"
    time_rejection="NONE"
    scalar_rejection="NONE"
    frame_rejection="NONE"
    try:
        with subprocess.Popen([adb,"-s",serial,"shell",script],stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL) as p:
            try:
                deadline=time.monotonic()+1050
                while p.poll() is None and not stop and time.monotonic()<deadline:
                    time.sleep(.2)
                if p.poll() is not None:
                    payload=p.stdout.read(161)
                    if p.returncode==0:
                        reason,native,rejection,time_rejection,scalar_rejection,frame_rejection=classify_observations(payload)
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
    # Keep the original schema/receipt and process return gate unchanged.
    # Separate optional category-only evidence may not change the EXIT outcome.
    if reason=="CRASH_NATIVE" and out.name=="comms-exit-observations.json":
        detail=out.with_name("comms-native-observations.json")
        if not detail.exists() and not detail.is_symlink():
            try:
                with detail.open("x",encoding="utf-8") as f:
                    json.dump({"schema":1,"scope":"optional-ordinary-comms-guest-native-category",
                               "diagnosticOnly":True,"ordinaryGateValidated":False,"source":source,
                               "runId":run,"runAttempt":attempt,"exitReason":reason,
                               "nativeCategory":native,"rejectionCategory":rejection,
                               "timeRejectionCategory":time_rejection,"scalarRejectionCategory":scalar_rejection,"frameRejectionCategory":frame_rejection},f,separators=(",",":"));f.write("\n")
            except OSError:
                pass
    return 0 if reason in VALUES and not reason.startswith("HELD_") and reason!="NO_READY" else 1

if __name__=="__main__":raise SystemExit(main())
