"""Synthetic owned-AVD focus observation; no raw window titles or other-app identifiers leave the guest."""
import json, os, re, selectors, signal, subprocess, sys, time
from pathlib import Path

MARKER = re.compile(rb"v1:(before|focused|failed):([1-4]):(app\.hypou\.explore\.kmp(?:\.test)?)")
# All external identities/window titles/types remain inside the guest. The only adb
# sample stdout accepted by this monitor is one fixed-enum line.
SHELL = r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
package='__PACKAGE__'
focus=HELD_DUMP
app=HELD_DUMP
type=HELD_DUMP
owner=HELD
owner_uid=HELD
phone_class=HELD
emit() { printf 'FOCUS=%s APP=%s TYPE=%s OWNER=%s OWNER_UID=%s PHONE_CLASS=%s\n' "$focus" "$app" "$type" "$owner" "$owner_uid" "$phone_class"; }
line_count() { printf '%s\n' "$1" | grep -cE "$2"; }
get_displays() {
    dumpsys -t 1 window displays 2>/dev/null |
        grep -E '^[[:space:]]*(Display: mDisplayId=|mCurrentFocus=|mFocusedApp=)' |
        head -c 16385
}
component_class() {
    title=$1
    case "$title" in
        "$package/androidx.activity.ComponentActivity") printf EXPECTED_COMPONENT; return;;
        "$package/.ComponentActivity") printf OWN_OTHER_COMPONENT; return;;
    esac
    if printf '%s\n' "$title" | grep -qE '^[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+$'; then
        owner=${title%%/*}
        case "$owner" in
            "$package") printf OWN_OTHER_COMPONENT;;
            com.android.systemui) printf SYSTEM_UI_COMPONENT;;
            com.android.permissioncontroller|com.google.android.permissioncontroller) printf PERMISSION_CONTROLLER_COMPONENT;;
            com.android.launcher3|com.google.android.apps.nexuslauncher) printf LAUNCHER_COMPONENT;;
            com.google.android.inputmethod.latin|com.android.inputmethod.latin) printf IME_COMPONENT;;
            *) printf OTHER_COMPONENT;;
        esac
        return
    fi
    case "$title" in
        'Application Error:'*|'Application Not Responding:'*|'App Not Responding:'*) printf ERROR_OR_ANR_TITLE;;
        InputMethod|InputMethodDialog) printf IME_TITLE;;
        *) printf OTHER_TITLE;;
    esac
}
if ! display=$(get_displays); then emit; exit; fi
if [ "${#display}" -gt 16384 ]; then
    focus=HELD_OVERSIZE; app=HELD_OVERSIZE; type=HELD_OVERSIZE; emit; exit
fi
if [ "$(line_count "$display" '^[[:space:]]*Display: mDisplayId=')" != 1 ] ||
   [ "$(line_count "$display" '^[[:space:]]*Display: mDisplayId=0([[:space:]]|$)')" != 1 ] ||
   [ "$(line_count "$display" '^[[:space:]]*mCurrentFocus=')" != 1 ] ||
   [ "$(line_count "$display" '^[[:space:]]*mFocusedApp=')" != 1 ]; then
    focus=HELD_DISPLAY_OR_SHAPE; app=HELD_DISPLAY_OR_SHAPE; type=HELD_DISPLAY_OR_SHAPE; emit; exit
fi
current=$(printf '%s\n' "$display" | sed -nE 's/^[[:space:]]*mCurrentFocus=(.*)$/\1/p')
focused=$(printf '%s\n' "$display" | sed -nE 's/^[[:space:]]*mFocusedApp=(.*)$/\1/p')
focus=HELD_UNRECOGNIZED; app=HELD_UNRECOGNIZED; type=HELD_CURRENT_SHAPE
if [ "$current" = null ]; then
    focus=NONE; type=NONE; owner=NONE; owner_uid=NONE; phone_class=NONE
else
    title=$(printf '%s\n' "$current" | sed -nE 's/^Window\{[0-9a-f]+ u[0-9]+ (.+)\}$/\1/p')
    if [ -n "$title" ]; then current_title=$title; focus=$(component_class "$title"); fi
fi
if [ "$focused" = null ]; then
    app=NONE
else
    title=$(printf '%s\n' "$focused" | sed -nE 's/^ActivityRecord\{[0-9a-f]+ u[0-9]+ ([A-Za-z0-9_.$]+\/[A-Za-z0-9_.$]+) t-?[0-9]+[^}]*\}+$/\1/p')
    if [ -n "$title" ]; then app=$(component_class "$title"); fi
fi
if [ "$focus" = NONE ] || [ "$focus" = HELD_UNRECOGNIZED ]; then emit; exit; fi
# RootWindowContainer.getWindowsByName parses a signed positive hexadecimal int;
# prevent title-substring fallback by accepting only canonical positive int hashes.
id=$(printf '%s\n' "$current" | sed -nE 's/^Window\{([0-9a-f]+) u[0-9]+ .+\}$/\1/p')
if ! printf '%s\n' "$id" | grep -qE '^([1-9a-f][0-9a-f]{0,6}|[1-7][0-9a-f]{7})$'; then
    type=HELD_ID; emit; exit
fi
# WMS selective identity query; its global footer is suppressed inside the guest.
if ! detail=$(dumpsys -t 1 window "$id" 2>/dev/null |
       grep -E '^  Window #[0-9]+ Window\{|^    mOwnerUid=|^    mAttrs=\{' | head -c 16385); then
    type=HELD_DETAIL; emit; exit
fi
if [ "${#detail}" -gt 16384 ]; then type=HELD_OVERSIZE; emit; exit; fi
if [ "$(line_count "$detail" '^  Window #[0-9]+ Window\{')" != 1 ] ||
   [ "$(line_count "$detail" '^    mAttrs=\{')" != 1 ]; then type=HELD_DETAIL_SHAPE; emit; exit; fi
header=$(printf '%s\n' "$detail" | sed -nE 's/^  Window #0 (Window\{.+\}):$/\1/p')
attrs=$(printf '%s\n' "$detail" | sed -nE '/^    mAttrs=\{/p')
if [ "$header" != "$current" ]; then type=HELD_DETAIL_SHAPE; emit; exit; fi
# LayoutParams.toString places the fixed type token before later attrs/title.
# Reject ambiguous/missing type; never print the raw attribute text.
if [ -z "$attrs" ] || ! printf '%s\n' "$attrs" | grep -q ' ty='; then type=HELD_DETAIL_SHAPE; emit; exit; fi
rest=${attrs#* ty=}
case "$rest" in *' ty='*) type=HELD_DETAIL_SHAPE; emit; exit;; esac
# API35 LayoutParams @IntToString: all 48 source-defined window type names.
# ViewDebug.intToString falls back to Integer.toString; map only the same
# 48 exact source constants. Never send a raw numeric or symbolic token.
candidate=$(printf '%s\n' "$rest" | sed -nE 's/^([^[:space:]}]+)([[:space:]}].*|$)/\1/p')
case "$candidate" in
    BASE_APPLICATION|APPLICATION|APPLICATION_STARTING|DRAWN_APPLICATION|APPLICATION_PANEL|APPLICATION_MEDIA|APPLICATION_SUB_PANEL|APPLICATION_ABOVE_SUB_PANEL|APPLICATION_ATTACHED_DIALOG|APPLICATION_MEDIA_OVERLAY|STATUS_BAR|SEARCH_BAR|PHONE|SYSTEM_ALERT|KEYGUARD|TOAST|SYSTEM_OVERLAY|PRIORITY_PHONE|SYSTEM_DIALOG|KEYGUARD_DIALOG|SYSTEM_ERROR|INPUT_METHOD|INPUT_METHOD_DIALOG|WALLPAPER|STATUS_BAR_PANEL|SECURE_SYSTEM_OVERLAY|DRAG|STATUS_BAR_SUB_PANEL|POINTER|NAVIGATION_BAR|VOLUME_OVERLAY|BOOT_PROGRESS|INPUT_CONSUMER|NAVIGATION_BAR_PANEL|DISPLAY_OVERLAY|MAGNIFICATION_OVERLAY|PRESENTATION|PRIVATE_PRESENTATION|VOICE_INTERACTION|ACCESSIBILITY_OVERLAY|VOICE_INTERACTION_STARTING|DOCK_DIVIDER|QS_DIALOG|SCREENSHOT|APPLICATION_OVERLAY|ACCESSIBILITY_MAGNIFICATION_OVERLAY|NOTIFICATION_SHADE|STATUS_BAR_ADDITIONAL) type=$candidate;;
    1) type=BASE_APPLICATION;;
    2) type=APPLICATION;;
    3) type=APPLICATION_STARTING;;
    4) type=DRAWN_APPLICATION;;
    1000) type=APPLICATION_PANEL;;
    1001) type=APPLICATION_MEDIA;;
    1002) type=APPLICATION_SUB_PANEL;;
    1005) type=APPLICATION_ABOVE_SUB_PANEL;;
    1003) type=APPLICATION_ATTACHED_DIALOG;;
    1004) type=APPLICATION_MEDIA_OVERLAY;;
    2000) type=STATUS_BAR;;
    2001) type=SEARCH_BAR;;
    2002) type=PHONE;;
    2003) type=SYSTEM_ALERT;;
    2004) type=KEYGUARD;;
    2005) type=TOAST;;
    2006) type=SYSTEM_OVERLAY;;
    2007) type=PRIORITY_PHONE;;
    2008) type=SYSTEM_DIALOG;;
    2009) type=KEYGUARD_DIALOG;;
    2010) type=SYSTEM_ERROR;;
    2011) type=INPUT_METHOD;;
    2012) type=INPUT_METHOD_DIALOG;;
    2013) type=WALLPAPER;;
    2014) type=STATUS_BAR_PANEL;;
    2015) type=SECURE_SYSTEM_OVERLAY;;
    2016) type=DRAG;;
    2017) type=STATUS_BAR_SUB_PANEL;;
    2018) type=POINTER;;
    2019) type=NAVIGATION_BAR;;
    2020) type=VOLUME_OVERLAY;;
    2021) type=BOOT_PROGRESS;;
    2022) type=INPUT_CONSUMER;;
    2024) type=NAVIGATION_BAR_PANEL;;
    2026) type=DISPLAY_OVERLAY;;
    2027) type=MAGNIFICATION_OVERLAY;;
    2037) type=PRESENTATION;;
    2030) type=PRIVATE_PRESENTATION;;
    2031) type=VOICE_INTERACTION;;
    2032) type=ACCESSIBILITY_OVERLAY;;
    2033) type=VOICE_INTERACTION_STARTING;;
    2034) type=DOCK_DIVIDER;;
    2035) type=QS_DIALOG;;
    2036) type=SCREENSHOT;;
    2038) type=APPLICATION_OVERLAY;;
    2039) type=ACCESSIBILITY_MAGNIFICATION_OVERLAY;;
    2040) type=NOTIFICATION_SHADE;;
    2041) type=STATUS_BAR_ADDITIONAL;;
    *)
        if printf '%s\n' "$candidate" | grep -qE '^(0|-?[1-9][0-9]{0,9})$'; then
            # Java Integer.toString's canonical signed int range, not raw
            # numbers or arbitrary unknown symbols in the diagnostic output.
            case "$candidate" in -*) digits=${candidate#-}; maximum=2147483648;; *) digits=$candidate; maximum=2147483647;; esac
            if [ "${#digits}" -eq 10 ] && [[ "$digits" > "$maximum" ]]; then
                type=HELD_TYPE_SYNTAX
            else
                type=HELD_UNMAPPED_DECIMAL
            fi
        elif printf '%s\n' "$candidate" | grep -qE '^[A-Z_]+$'; then
            type=HELD_UNMAPPED_SYMBOL
        else
            type=HELD_TYPE_SYNTAX
        fi;;
esac
# The same exact selected WindowState.dump record prints mOwnerUid (session
# uid) and mAttrs.packageName before mAttrs. Classify only that single line
# between matching header and attributes; no package/UID query or raw export.
# Package names are reported metadata, NOT an independent package-to-UID
# authentication. The distinct UID class conveys only exact Process.SYSTEM_UID.
owner_meta=$(printf '%s\n' "$detail" | sed -n '2p')
if [ "$(line_count "$detail" '^    mOwnerUid=')" = 1 ] &&
   [ "$(printf '%s\n' "$detail" | sed -n '1p')" = "  Window #0 $header:" ] &&
   [ "$(printf '%s\n' "$detail" | sed -n '3p')" = "$attrs" ] &&
   [ "$(line_count "$detail" '^.*$')" = 3 ]; then
    binding=$(printf '%s\n' "$owner_meta" | sed -nE 's/^    mOwnerUid=(0|[1-9][0-9]{0,9}) showForAllUsers=(true|false) package=([A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)*) appop=[^[:space:]]+$/\1 \3/p')
    if [ -n "$binding" ]; then
        owner_number=${binding%% *}
        owner_package=${binding#* }
        if [ "$owner_package" != null ] &&
           { [ "${#owner_number}" -lt 10 ] || [[ "$owner_number" < 2147483648 ]]; }; then
            case "$owner_number" in 1000) owner_uid=SYSTEM_UID;; *) owner_uid=OTHER;; esac
            case "$owner_package" in
                "$package") owner=OWN;;
                com.android.systemui) owner=SYSTEMUI;;
                com.android.inputmethod.latin|com.google.android.inputmethod.latin) owner=INPUT;;
                *) if [ "$owner_uid" = SYSTEM_UID ]; then owner=SYSTEM_UID; else owner=OTHER; fi;;
            esac
        fi
    fi
fi
# A second exact display sample is a correlation fence, not proof against ABA.
# If the sampled focus/app changed, no type claim is made.
if ! after=$(get_displays); then type=HELD_RECHECK; owner=HELD; owner_uid=HELD; emit; exit; fi
if [ "${#after}" -gt 16384 ] || [ "$after" != "$display" ]; then
    type=HELD_FOCUS_CHANGED; owner=HELD; owner_uid=HELD
fi
# API35 AppWarnings.java creates four TYPE_PHONE dialogs in the system process.
# Their Window.LayoutParams titles are exact CTS-stable literals. Compare only
# inside this already correlated record; do not export titles/identities or claim
# a target package, reason or authentic dialog identity from metadata alone.
case "$type:$owner_uid" in
    PHONE:SYSTEM_UID)
        phone_class=OTHER_SYSTEM_PHONE
        if [ "$owner_package" = android ] && [ "$focus" = OTHER_TITLE ]; then
            case "$current_title" in
                UnsupportedDisplaySizeDialog) phone_class=APP_WARNING_DISPLAY_SIZE;;
                UnsupportedCompileSdkDialog) phone_class=APP_WARNING_COMPILE_SDK;;
                DeprecatedTargetSdkVersionDialog) phone_class=APP_WARNING_TARGET_SDK;;
                DeprecatedAbiDialog) phone_class=APP_WARNING_ABI;;
            esac
        fi;;
    HELD_*:*|*:HELD) ;;
    *:SYSTEM_UID|*:OTHER) phone_class=NOT_SYSTEM_PHONE;;
esac
emit"""
CLASSES = frozenset("""NONE EXPECTED_COMPONENT OWN_OTHER_COMPONENT SYSTEM_UI_COMPONENT
PERMISSION_CONTROLLER_COMPONENT LAUNCHER_COMPONENT IME_COMPONENT OTHER_COMPONENT
ERROR_OR_ANR_TITLE IME_TITLE OTHER_TITLE HELD_DUMP HELD_OVERSIZE
HELD_DISPLAY_OR_SHAPE HELD_UNRECOGNIZED""".split())
TYPES = frozenset("""BASE_APPLICATION APPLICATION APPLICATION_STARTING DRAWN_APPLICATION APPLICATION_PANEL
APPLICATION_MEDIA APPLICATION_SUB_PANEL APPLICATION_ABOVE_SUB_PANEL
APPLICATION_ATTACHED_DIALOG APPLICATION_MEDIA_OVERLAY STATUS_BAR SEARCH_BAR PHONE
SYSTEM_ALERT KEYGUARD TOAST SYSTEM_OVERLAY PRIORITY_PHONE SYSTEM_DIALOG KEYGUARD_DIALOG
SYSTEM_ERROR INPUT_METHOD INPUT_METHOD_DIALOG WALLPAPER STATUS_BAR_PANEL
SECURE_SYSTEM_OVERLAY DRAG STATUS_BAR_SUB_PANEL POINTER NAVIGATION_BAR VOLUME_OVERLAY
BOOT_PROGRESS INPUT_CONSUMER NAVIGATION_BAR_PANEL DISPLAY_OVERLAY MAGNIFICATION_OVERLAY
PRESENTATION PRIVATE_PRESENTATION VOICE_INTERACTION ACCESSIBILITY_OVERLAY
VOICE_INTERACTION_STARTING DOCK_DIVIDER QS_DIALOG SCREENSHOT APPLICATION_OVERLAY
ACCESSIBILITY_MAGNIFICATION_OVERLAY NOTIFICATION_SHADE STATUS_BAR_ADDITIONAL NONE
HELD_DUMP HELD_OVERSIZE HELD_DISPLAY_OR_SHAPE HELD_CURRENT_SHAPE HELD_ID HELD_DETAIL
HELD_DETAIL_SHAPE HELD_UNMAPPED_DECIMAL HELD_UNMAPPED_SYMBOL HELD_TYPE_SYNTAX HELD_RECHECK
HELD_FOCUS_CHANGED""".split())
OWNER_CLASSES = frozenset("NONE HELD SYSTEM_UID SYSTEMUI INPUT OWN OTHER".split())
OWNER_UID_CLASSES = frozenset("NONE HELD SYSTEM_UID OTHER".split())
PHONE_CLASSES = frozenset("NONE HELD NOT_SYSTEM_PHONE OTHER_SYSTEM_PHONE APP_WARNING_DISPLAY_SIZE APP_WARNING_COMPILE_SDK APP_WARNING_TARGET_SDK APP_WARNING_ABI".split())
LINE = re.compile(rb"FOCUS=([A-Z_]+) APP=([A-Z_]+) TYPE=([A-Z_]+) OWNER=([A-Z_]+) OWNER_UID=([A-Z_]+) PHONE_CLASS=([A-Z_]+)\r?\n")
PACKAGES = frozenset({"app.hypou.explore.kmp","app.hypou.explore.kmp.test"})

def guest_script(package):
    if package not in PACKAGES: raise ValueError("Unexpected fixture package")
    return SHELL.replace("__PACKAGE__", package)

def held(reason):
    return {"currentFocus":reason,"focusedApp":reason,"currentType":reason,"currentOwnerClass":"HELD","currentOwnerUidClass":"HELD","currentSystemPhoneClass":"HELD"}

def classify(payload):
    if len(payload)>256: return held("HELD_GUEST_OUTPUT")
    match=LINE.fullmatch(payload)
    if not match: return held("HELD_GUEST_OUTPUT")
    focus,app,typ,owner,owner_uid,phone_class=(g.decode("ascii") for g in match.groups())
    if (focus not in CLASSES or app not in CLASSES or typ not in TYPES or
        owner not in OWNER_CLASSES or owner_uid not in OWNER_UID_CLASSES or phone_class not in PHONE_CLASSES):
        return held("HELD_GUEST_OUTPUT")
    if (owner=="NONE")!=(owner_uid=="NONE") or (owner=="HELD")!=(owner_uid=="HELD"):
        return held("HELD_GUEST_OUTPUT")
    if (focus=="NONE")!=(owner=="NONE") or (typ=="NONE")!=(owner=="NONE"):
        return held("HELD_GUEST_OUTPUT")
    if ((owner=="SYSTEM_UID" and owner_uid!="SYSTEM_UID") or
        (owner=="OTHER" and owner_uid!="OTHER") or
        (owner not in {"NONE","HELD"} and (focus.startswith("HELD_") or
          typ.startswith("HELD_") and typ not in {"HELD_UNMAPPED_DECIMAL","HELD_UNMAPPED_SYMBOL","HELD_TYPE_SYNTAX"}))):
        return held("HELD_GUEST_OUTPUT")
    if owner_uid=="NONE":
        if phone_class!="NONE": return held("HELD_GUEST_OUTPUT")
    elif typ.startswith("HELD_") or owner_uid=="HELD":
        if phone_class!="HELD": return held("HELD_GUEST_OUTPUT")
    elif typ=="PHONE" and owner_uid=="SYSTEM_UID":
        if phone_class!="OTHER_SYSTEM_PHONE" and not (phone_class.startswith("APP_WARNING_") and
            focus=="OTHER_TITLE" and owner=="SYSTEM_UID"):
            return held("HELD_GUEST_OUTPUT")
    elif phone_class!="NOT_SYSTEM_PHONE":
        return held("HELD_GUEST_OUTPUT")
    return {"currentFocus":focus,"focusedApp":app,"currentType":typ,"currentOwnerClass":owner,"currentOwnerUidClass":owner_uid,
            "currentSystemPhoneClass":phone_class}

def main():
    adb, serial, out = sys.argv[1:]
    if serial!="emulator-5556" or not Path(adb).is_absolute():
        raise SystemExit("Unexpected diagnostic transport")
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","");attempt=os.environ.get("GITHUB_RUN_ATTEMPT","")
    if not re.fullmatch(r"[0-9a-f]{40}",source) or not re.fullmatch(r"[1-9][0-9]{0,20}",run) or attempt!="1":
        raise SystemExit("Unexpected diagnostic run identity")
    out=Path(out)
    if out.exists() or out.is_symlink() or not out.parent.is_dir() or out.parent.is_symlink():
        raise SystemExit("Unexpected diagnostic path")
    stop=False; events=[]; errors=[]
    def halt(signum, frame):
        nonlocal stop
        stop=True
    signal.signal(signal.SIGTERM,halt)
    signal.signal(signal.SIGINT,halt)
    with subprocess.Popen([adb,"-s",serial,"logcat","-T","1","-v","raw","HypouExploreFocusDiag:I","*:S"],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL) as p:
        try:
            with selectors.DefaultSelector() as sel:
                sel.register(p.stdout,selectors.EVENT_READ)
                pending=b""
                known=set()
                while not stop:
                    if not sel.select(0.25):
                        if stop: break
                        if p.poll() is not None:
                            errors.append("LOGCAT_EXIT"); break
                        continue
                    if stop: break
                    chunk=os.read(p.stdout.fileno(),4096)
                    if stop: break
                    if not chunk:
                        errors.append("LOGCAT_EOF"); break
                    pending+=chunk
                    if len(pending)>16384:
                        errors.append("LOGCAT_OVERSIZE"); break
                    while b"\n" in pending:
                        row,pending=pending.split(b"\n",1)
                        match=MARKER.fullmatch(row.rstrip(b"\r"))
                        if not match: continue
                        stage,sequence,package=(match[1].decode(),int(match[2]),match[3].decode())
                        key=(sequence,stage)
                        if key in known or len(known)>=8:
                            errors.append("DUPLICATE_OR_EXCESS_MARKER"); stop=True; break
                        known.add(key)
                        stamp=time.monotonic_ns()
                        try:
                            sample=subprocess.run([adb,"-s",serial,"shell",guest_script(package)],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=4,check=True)
                            classification=classify(sample.stdout)
                        except (OSError,subprocess.SubprocessError):
                            classification=held("HELD_DUMP")
                        events.append({"stage":stage,"sequence":sequence,"monotonicNs":stamp,**classification})
        finally:
            if p.poll() is None:
                p.terminate()
                try:p.wait(2)
                except subprocess.TimeoutExpired:
                    p.kill()
                    p.wait(2)
    result={"schema":5,"scope":"optional-ordinary-explore-focus-diagnostic","diagnosticOnly":True,"ordinaryGateValidated":False,"source":source,"runId":run,"runAttempt":attempt,"events":events,"errors":errors}
    with out.open("x",encoding="utf-8") as f: json.dump(result,f,separators=(",",":"));f.write("\n")
    print("Focus observations:",len(events),"monitor errors:",len(errors))
    return 0 if events and not errors else 1
if __name__=="__main__": raise SystemExit(main())
