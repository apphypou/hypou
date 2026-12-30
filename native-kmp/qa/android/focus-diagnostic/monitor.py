"""Synthetic owned-AVD focus observation; no raw window titles or other-app identifiers are emitted."""
import json, os, re, selectors, signal, subprocess, sys, time
from pathlib import Path

MARKER = re.compile(rb"v1:(before|focused|failed):([1-4]):(app\.hypou\.explore\.kmp(?:\.test)?)")
WINDOW = re.compile(r"Window\{[0-9a-f]+ u[0-9]+ (.+)\}")
APP = re.compile(r"ActivityRecord\{[0-9a-f]+ u[0-9]+ ([A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+) t-?[0-9]+[^}]*\}+")
COMP = re.compile(r"[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+")
SHELL = "dumpsys -t 2 window displays | grep -E '^[[:space:]]*(Display: mDisplayId=|mCurrentFocus=|mFocusedApp=)' | head -c 16385"

def component_class(title, package):
    if title == package + "/androidx.activity.ComponentActivity":
        return "EXPECTED_COMPONENT"
    if title in (package + "/.ComponentActivity",):
        # A relative component name is not the required qualified activity.
        return "OWN_OTHER_COMPONENT"
    if COMP.fullmatch(title):
        owner = title.split("/", 1)[0]
        if owner == package: return "OWN_OTHER_COMPONENT"
        if owner == "com.android.systemui": return "SYSTEM_UI_COMPONENT"
        if owner in {"com.android.permissioncontroller", "com.google.android.permissioncontroller"}: return "PERMISSION_CONTROLLER_COMPONENT"
        if owner in {"com.android.launcher3", "com.google.android.apps.nexuslauncher"}: return "LAUNCHER_COMPONENT"
        if owner in {"com.google.android.inputmethod.latin", "com.android.inputmethod.latin"}: return "IME_COMPONENT"
        return "OTHER_COMPONENT"
    if title.startswith(("Application Error:", "Application Not Responding:", "App Not Responding:")):
        return "ERROR_OR_ANR_TITLE"
    if title in {"InputMethod","InputMethodDialog"}: return "IME_TITLE"
    return "OTHER_TITLE"

def classify(payload, package):
    if len(payload) > 16384:
        return {"currentFocus":"HELD_OVERSIZE","focusedApp":"HELD_OVERSIZE"}
    try: rows = payload.decode("utf-8", errors="strict").splitlines()
    except UnicodeError:
        return {"currentFocus":"HELD_ENCODING","focusedApp":"HELD_ENCODING"}
    displays = [r.strip() for r in rows if r.strip().startswith("Display: mDisplayId=")]
    current = [r.strip().partition("=")[2] for r in rows if r.strip().startswith("mCurrentFocus=")]
    apps = [r.strip().partition("=")[2] for r in rows if r.strip().startswith("mFocusedApp=")]
    if len(displays)!=1 or not re.match(r"^Display: mDisplayId=0(?:\s|$)",displays[0]) or len(current)!=1 or len(apps)!=1:
        return {"currentFocus":"HELD_DISPLAY_OR_SHAPE","focusedApp":"HELD_DISPLAY_OR_SHAPE"}
    def pick(value, pattern):
        if value=="null": return "NONE"
        m=pattern.fullmatch(value)
        return component_class(m.group(1),package) if m else "HELD_UNRECOGNIZED"
    return {"currentFocus":pick(current[0],WINDOW),"focusedApp":pick(apps[0],APP)}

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
                            sample=subprocess.run([adb,"-s",serial,"shell",SHELL],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=3,check=True)
                            classification=classify(sample.stdout,package)
                        except (OSError,subprocess.SubprocessError):
                            classification={"currentFocus":"HELD_DUMP","focusedApp":"HELD_DUMP"}
                        events.append({"stage":stage,"sequence":sequence,"monotonicNs":stamp,**classification})
        finally:
            if p.poll() is None:
                p.terminate()
                try:p.wait(2)
                except subprocess.TimeoutExpired:
                    p.kill()
                    p.wait(2)
    result={"schema":1,"scope":"optional-ordinary-explore-focus-diagnostic","diagnosticOnly":True,"ordinaryGateValidated":False,"source":source,"runId":run,"runAttempt":attempt,"events":events,"errors":errors}
    with out.open("x",encoding="utf-8") as f: json.dump(result,f,separators=(",",":"));f.write("\n")
    print("Focus observations:",len(events),"monitor errors:",len(errors))
    return 0 if events and not errors else 1
if __name__=="__main__": raise SystemExit(main())
