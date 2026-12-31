"""Optional one-case typed-result differential after the exact failed ordinary API35 gate.
No raw guest logs, instrumentation output, identifiers, or process data are emitted.
Never used to change the mandatory Gradle/XML result or count.
"""
import hashlib, json, os, re, secrets, signal, subprocess, sys, tempfile, time
from pathlib import Path
from xml.etree import ElementTree as ET

PACKAGE="app.hypou.comms.kmp.test"
RUNNER="app.hypou.comms.HypouOwnedCommsTestRunner"
CASE="app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"
CLASS, METHOD=CASE.split("#")
INVENTORY="251e30186e72986ebce0104bc4de75bc0a783d595dfa51054b28af2e504256f8"
MISSING="e2f5174af08b77b776d183b61bfdfbaf9ee4dd0cbafaf4801e048d5707e4b66f"
COUNTS={"androidApp":33,"feature-account":32,"feature-comms":49,"feature-explore":55,"feature-market":78}
PHASE_PREFIX=["READY","INBOX_LATE_START","INBOX_LATE_MOUNTED","INBOX_LATE_INITIAL_VISIBLE",
              "INBOX_LATE_READ_PENDING","INBOX_LATE_OBSOLETE_SIGNAL","INBOX_LATE_OBSOLETE_CALL_ENTER",
              "INBOX_LATE_SECOND_READ_DENIAL"]
PHASE_AFTER_CONSTRUCTION=PHASE_PREFIX+["INBOX_LATE_DENIAL_CONSTRUCTED"]
PHASE_AFTER_CATCH=PHASE_AFTER_CONSTRUCTION+["INBOX_LATE_DENIAL_CAUGHT"]
def exact_prior_denial_phase(values):
    # Only the known original throwing regression ending after construction
    # and before catch entry can activate this different experiment.
    wanted=PHASE_AFTER_CONSTRUCTION[1:]
    return (bool(values) and values[0]=="READY" and len(values)>=len(wanted)+1 and
            values[-len(wanted):]==wanted and "INBOX_LATE_DENIAL_CAUGHT" not in values and
            "INBOX_LATE_TYPED_DENIAL_RETURNED" not in values)
ENV_NAMES=("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")
def sha(path):
    with path.open("rb") as f: return hashlib.file_digest(f,"sha256").hexdigest()
def load(path):
    if path.is_symlink() or not path.is_file() or path.stat().st_size>200000: raise ValueError("receipt unavailable")
    return json.loads(path.read_text(encoding="utf-8"))
def exact_failure(j, inventory):
    if (j.get("scope")!="offline-compose-instrumentation" or j.get("deviceApi")!=35 or
        j.get("inventorySha256")!=INVENTORY or j.get("valid") is not False or
        any(j.get(k) is not False for k in ("physical","realProvider","staging")) or
        type(j.get("gradleExitCode")) is not int or not 0<j["gradleExitCode"]<124 or
        [j.get(k) for k in ("expected","passed","failed","errored","skipped","notRun")]!=[247,218,1,0,0,28] or
        set(j.get("modules",{}))!=set(COUNTS) or set(inventory)!=set(COUNTS)): return False
    for m,n in COUNTS.items():
        t=j["modules"][m]; wanted=inventory[m]; states=t.get("results",{})
        if type(wanted) is not list or len(wanted)!=n or len(set(wanted))!=n: return False
        if any(t.get(k)!=[] for k in ("unexpected","duplicate","issues")): return False
        if sorted(states)!=t.get("cases") or set(states)-set(wanted): return False
        missing=sorted(set(wanted)-set(states))
        if t.get("missing")!=missing: return False
        if m=="feature-comms":
            if (hashlib.sha256(json.dumps(missing,separators=(",",":")).encode()).hexdigest()!=MISSING or
                len(missing)!=28 or states.get(CASE)!="failure" or
                any(v!="passed" for k,v in states.items() if k!=CASE) or t.get("exact") is not False or
                [t.get(k) for k in ("expected","passed","failed","errored","skipped")]!=[49,20,1,0,0]): return False
        elif (missing or any(v!="passed" for v in states.values()) or t.get("exact") is not True or
              [t.get(k) for k in ("expected","passed","failed","errored","skipped")]!=[n,n,0,0,0]): return False
    return True
def bound(j,source,run,scope):
    return (j.get("schema")==1 and j.get("scope")==scope and j.get("diagnosticOnly") is True
            and j.get("ordinaryGateValidated") is False and j.get("source")==source
            and j.get("runId")==run and j.get("runAttempt")=="1")
def phases(j,source,run):
    if not bound(j,source,run,"optional-ordinary-comms-crash-diagnostic") or j.get("errors")!=[]:
        return []
    events=j.get("events",[])
    if not events or len(events)>44: return []
    values=[]
    for i,e in enumerate(events,1):
        if e.get("sequence")!=i or e.get("category")!="NONE" or type(e.get("phase")) is not str: return []
        values.append(e["phase"])
    return values if len(values)==len(set(values)) else []
def exact_native(j,source,run):
    return bound(j,source,run,"optional-ordinary-comms-guest-exit-reason") and j.get("reason")=="CRASH_NATIVE"
def manifest_ok(raw):
    try:
        m=ET.fromstring(raw); i=m.findall("instrumentation"); sdk=m.findall("uses-sdk")
        a="{http://schemas.android.com/apk/res/android}"
        return (m.tag=="manifest" and m.get("package")==PACKAGE and len(i)==1 and
                i[0].get(a+"name")==RUNNER and i[0].get(a+"targetPackage")==PACKAGE and
                len(sdk)==1 and sdk[0].get(a+"minSdkVersion")=="24")
    except ET.ParseError: return False
# Reads only the fixed existing test package. Raw path/hash stays in guest.
APK_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
raw=$(pm path --user 0 app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
if [ "$raw" = '|1' ]; then printf 'APK_ABSENT\n'; exit; fi
[ "$(printf '%s' "$raw" | wc -c)" -le 512 ] || { printf 'APK_PATH_HELD\n'; exit; }
path=$(printf '%s' "$raw" | awk '
 NR==1 && /^package:\/data\/app\/[A-Za-z0-9_~.\/=-]+\/base\.apk$/ && $0 !~ /\/\.\.?(\/|$)/ {p=substr($0,9);next}
 NR==2 && $0=="|0" {ok=1;next}
 {bad=1}
 END {if(bad || NR!=2 || !ok || p=="")exit 1;print p}') || { printf 'APK_PATH_HELD\n'; exit; }
sum=$(toybox sha256sum "$path") || { printf 'APK_HASH_HELD\n'; exit; }
[ "$sum" = "__APK_SHA__  $path" ] || { printf 'APK_HASH_HELD\n'; exit; }
printf 'APK_EXACT\n'
"""
# Isolated instrumentation's stdout is intentionally never exported; the
# strict parser accepts one exact START and one exact OK status, then one
# successful session result. Unknown stream/stack/record shapes hold.
TEST_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
pid=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$pid" = '|1' ] || { printf 'PRE_LIVE_OR_HELD\n'; exit; }
fixed=$(
 (
   toybox timeout -k 1 120 am instrument --user 0 -w -r -e class 'app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry' -e hypouOwnedCommsDiagnostic '__NONCE__' -e hypouOwnedCommsTypedDiagnostic '__NONCE__' -e hypouOwnedCommsExitDiagnostic 1 -e hypouOwnedFocusDiagnostic 1 app.hypou.comms.kmp.test/app.hypou.comms.HypouOwnedCommsTestRunner | head -c 65537
   [ "$?" = 0 ] || exit 1
   printf '__END_HYPOU_ISOLATED__\n'
 ) | awk '
   BEGIN{cl="app.hypou.comms.AndroidInboxProof"; te="lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"}
   function fail(){bad=1}
   function reset(){c=0;t=0;n=0;u=0;id=0;s=0}
   {
     if(sentinel){fail();next}
     if($0=="__END_HYPOU_ISOLATED__"){sentinel=1;next}
     bytes+=length($0)+1;if(bytes>65536 || length($0)>4096 || NR>2048 || $0 ~ /[[:cntrl:]]/){fail();next}
     if(final){fail();next}
     if($0=="INSTRUMENTATION_STATUS: class=" cl && stage<2){if(++c!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: test=" te && stage<2){if(++t!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: numtests=1" && stage<2){if(++n!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: current=1" && stage<2){if(++u!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: id=AndroidJUnitRunner" && stage<2){if(++id!=1)fail();next}
     if(($0=="INSTRUMENTATION_STATUS: stream=" || $0=="INSTRUMENTATION_STATUS: stream=.") && stage<2){if(++s!=1)fail();next}
     if(stage==0 && s==1 && $0==cl ":")next
     if($0=="" && !final)next
     if(($0=="INSTRUMENTATION_STATUS_CODE: 1" && stage==0) || ($0=="INSTRUMENTATION_STATUS_CODE: 0" && stage==1)){
       if(c!=1 || t!=1 || n!=1 || u!=1 || id!=1 || s!=1)fail()
       stage++;reset();next
     }
     if(stage==2 && $0=="INSTRUMENTATION_RESULT: stream=" && ++stream==1)next
     if(stage==2 && stream==1 && $0 ~ /^Time: [0-9]+(\.[0-9]+)?$/ && ++total==1)next
     if(stage==2 && stream==1 && total==1 && $0=="OK (1 test)" && ++ok==1)next
     if(stage==2 && stream==1 && total==1 && ok==1 && $0=="INSTRUMENTATION_CODE: -1"){final=1;next}
     fail()
   }
   END{if(!bad && sentinel==1 && final==1 && stage==2)print "AM_EXACT_ONE_PASS";else print "AM_HELD"}'
) || fixed=AM_HELD
case "$fixed" in AM_EXACT_ONE_PASS|AM_HELD) printf '%s\n' "$fixed";; *) printf 'AM_HELD\n';; esac
"""
def apk_hold(state):
    return {b"APK_PATH_HELD\n":"HELD_INSTALLED_PATH",
            b"APK_HASH_HELD\n":"HELD_INSTALLED_HASH",
            b"APK_ABSENT\n":"HELD_TEST_APK_ABSENT"}.get(state,"HELD_INSTALLED_TRANSPORT")
def fixed_command(argv,timeout=10,maximum=65536):
    # These callers either inspect the owned daemon/device identity or accept
    # fixed guest enums; do not print payload/error text.
    try:
        p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
        if p.returncode or len(p.stdout)>maximum:return b""
        return p.stdout
    except (OSError,subprocess.SubprocessError): return b""
LAUNCH_ARGS=("-avd","hypou_native_qa","-port","5556","-accel","on","-no-window","-no-audio",
             "-no-snapshot","-gpu","swiftshader_indirect","-no-boot-anim","-camera-back","none","-camera-front","none")
HOST_HELDS=frozenset(("HELD_HOST_BIND_TRANSPORT","HELD_HOST_PROC","HELD_HOST_PARENT",
                       "HELD_HOST_ENGINE","HELD_HOST_ARGV","HELD_HOST_GENERATION"))
def host_snapshot(fields,exe,cmdline,root,shell_pid):
    # Pure check of the exact launched host process. The Android launcher
    # rewrites argv[0] to the selected engine then execs the same argv.
    # -no-window selects the SDK's canonical -headless engine.
    if len(fields)<20 or fields[1]!=str(shell_pid):return "HELD_HOST_PARENT"
    generation=fields[19]
    if not re.fullmatch(r"[1-9][0-9]{0,18}",generation):return "HELD_HOST_GENERATION"
    if exe not in (root/"emulator",root/"qemu/linux-x86_64/qemu-system-x86_64",
                   root/"qemu/linux-x86_64/qemu-system-x86_64-headless"):
        return "HELD_HOST_ENGINE"
    if not cmdline.endswith(b"\0") or len(cmdline)>4096:return "HELD_HOST_ARGV"
    args=cmdline[:-1].split(b"\0")
    # Exact absolute program identity as well as the complete launch flags.
    if not args or args[0]!=os.fsencode(str(exe)) or tuple(args[1:])!=tuple(map(os.fsencode,LAUNCH_ARGS)):
        return "HELD_HOST_ARGV"
    return generation
def host_binding(emulator_pid,shell_pid):
    try:
        os.kill(emulator_pid,0)
        proc=Path("/proc")/str(emulator_pid)
        stat=(proc/"stat").read_text(encoding="ascii")
        if not stat.startswith(str(emulator_pid)+" (") or ") " not in stat:return "HELD_HOST_PROC"
        fields=stat[stat.rfind(") ")+2:].split()
        exe=(proc/"exe").resolve(strict=True)
        root=Path(os.environ["ANDROID_HOME"]).resolve(strict=True)/"emulator"
        with (proc/"cmdline").open("rb") as f:cmdline=f.read(4097)
        return host_snapshot(fields,exe,cmdline,root,shell_pid)
    except (OSError,ValueError,KeyError):return "HELD_HOST_PROC"
def owner(adb, serial, emulator_pid, shell_pid, generation):
    if serial!="emulator-5556" or os.environ.get("ANDROID_SERIAL")!=serial or any(os.environ.get(k) for k in ENV_NAMES):
        return "HELD_LOCAL_ADB"
    if generation in HOST_HELDS:return generation
    if not re.fullmatch(r"[1-9][0-9]{0,18}",generation):return "HELD_HOST_GENERATION"
    current=host_binding(emulator_pid,shell_pid)
    if current in HOST_HELDS:return current
    if current!=generation:return "HELD_HOST_GENERATION"
    devices=fixed_command([adb,"devices"],maximum=128).replace(b"\r",b"")
    if devices!=b"List of devices attached\nemulator-5556\tdevice\n\n":return "HELD_DEVICE_LIST"
    def get(*args): return fixed_command([adb,"-s",serial,"shell",*args],maximum=64).replace(b"\r",b"")
    if get("getprop","ro.build.version.sdk")!=b"35\n" or get("getprop","sys.boot_completed")!=b"1\n":return "HELD_GUEST_BOOT_API"
    if get("settings","get","global","airplane_mode_on")!=b"1\n" or get("am","get-current-user")!=b"0\n":return "HELD_GUEST_OFFLINE_USER"
    avd=[get("getprop",k) for k in ("ro.boot.qemu.avd_name","ro.kernel.qemu.avd_name")]
    qemu=[get("getprop",k) for k in ("ro.boot.qemu","ro.kernel.qemu")]
    if not (all(x in (b"\n",b"hypou_native_qa\n") for x in avd) and b"hypou_native_qa\n" in avd):return "HELD_GUEST_AVD"
    if not (all(x in (b"\n",b"1\n") for x in qemu) and b"1\n" in qemu):return "HELD_GUEST_QEMU"
    return "OWNER_EXACT"
def stop(p):
    if p is None:return
    if p.poll() is None:
        p.terminate()
        try:p.wait(4)
        except subprocess.TimeoutExpired:p.kill();p.wait(2)
# Full body proof is a strict fixed DAG of 21 unique phases. Only the
# synchronous invalidation callback return and subscription-dispose timing
# may interleave with the typed-result branch, in the specified bounds.
TYPED_CHAIN=("READY", "INBOX_LATE_START","INBOX_LATE_MOUNTED","INBOX_LATE_INITIAL_VISIBLE",
    "INBOX_LATE_READ_PENDING","INBOX_LATE_OBSOLETE_SIGNAL","INBOX_LATE_OBSOLETE_CALL_ENTER",
    "INBOX_LATE_SECOND_READ_DENIAL","INBOX_LATE_TYPED_DENIAL_RETURNED","INBOX_LATE_DENIAL_VISIBLE",
    "INBOX_LATE_SUB_RETIRED","INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED",
    "INBOX_LATE_MANUAL_RETRY","INBOX_LATE_REOPENED","INBOX_LATE_OBSOLETE_IGNORED",
    "INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE")
TYPED_RETURN="INBOX_LATE_OBSOLETE_CALL_RETURNED"
TYPED_CANCEL=("INBOX_LATE_FIRST_SUB_CANCEL_ENTER","INBOX_LATE_FIRST_SUB_CANCEL_EXIT")
TYPED_PHASES=frozenset(TYPED_CHAIN+(TYPED_RETURN,)+TYPED_CANCEL)
def typed_body(ph):
    if len(ph)!=21 or set(ph)!=TYPED_PHASES:return False
    index={v:i for i,v in enumerate(ph)}
    def ordered(*v):return all(index[a]<index[b] for a,b in zip(v,v[1:]))
    return (ordered(*TYPED_CHAIN) and
            ordered("INBOX_LATE_OBSOLETE_CALL_ENTER",TYPED_RETURN,"INBOX_LATE_DENIAL_VISIBLE") and
            ordered("INBOX_LATE_TYPED_DENIAL_RETURNED",*TYPED_CANCEL,"INBOX_LATE_SUB_RETIRED"))
OTHER_EXIT=frozenset("""SIGNALED LOW_MEMORY CRASH ANR INITIALIZATION_FAILURE PERMISSION_CHANGE
EXCESSIVE_RESOURCE_USAGE USER_REQUESTED USER_STOPPED DEPENDENCY_DIED OTHER FREEZER
PACKAGE_STATE_CHANGE PACKAGE_UPDATED""".split())
def exit_category(j,source,run):
    if not bound(j,source,run,"optional-ordinary-comms-guest-exit-reason"):return "HELD"
    reason=j.get("reason")
    if reason=="CRASH_NATIVE":return "NATIVE_CRASH"
    if reason=="EXIT_SELF":return "EXIT_SELF"
    if type(reason) is str and reason in OTHER_EXIT:return "OTHER_FIXED_EXIT"
    return "HELD"
def classify(am, ph, exit_state):
    if not ph or ph[:2]!=PHASE_PREFIX[:2] or any(x not in TYPED_PHASES for x in ph):
        return "HELD_UNBOUND_TEST"
    if exit_state=="NATIVE_CRASH":
        if "INBOX_LATE_TYPED_DENIAL_RETURNED" in ph:return "TYPED_NATIVE_AFTER_RETURN"
        return "TYPED_NATIVE_OTHER_PHASE"
    if not typed_body(ph):return "HELD_INCOMPLETE"
    if am!=b"AM_EXACT_ONE_PASS\n":return "TYPED_BODY_COMPLETE_AM_HELD"
    if exit_state=="EXIT_SELF":return "TYPED_EXACT_ONE_COMPLETED"
    if exit_state=="OTHER_FIXED_EXIT":return "TYPED_BODY_COMPLETE_OTHER_EXIT"
    return "TYPED_BODY_COMPLETE_EXIT_HELD"
def main():
    adb,serial,emulator_pid,shell_pid,generation,pre_sha,proof=sys.argv[1:]
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    if not re.fullmatch(r"[0-9a-f]{40}",source) or not re.fullmatch(r"[1-9][0-9]{0,20}",run) or os.environ.get("GITHUB_RUN_ATTEMPT")!="1":return
    if not Path(adb).is_absolute() or not re.fullmatch(r"[1-9][0-9]{0,8}",emulator_pid) or not re.fullmatch(r"[1-9][0-9]{0,8}",shell_pid) or not re.fullmatch(r"[0-9a-f]{64}",pre_sha):return
    proof=Path(proof); receipt=proof/"instrumentation.json"; target=proof/"comms-typed-result-observation.json"
    if target.exists() or target.is_symlink() or proof.is_symlink() or proof!=Path(os.environ["RUNNER_TEMP"])/"hypou-proof":return
    inventory_path=Path("qa/android/expected-instrumentation.json")
    if sha(inventory_path)!=INVENTORY or not exact_failure(load(receipt),load(inventory_path)):return
    if not exact_native(load(proof/"comms-exit-observations.json"),source,run):return
    old=phases(load(proof/"comms-observations.json"),source,run)
    if not exact_prior_denial_phase(old):return
    receipt_sha=sha(receipt); result="HELD_PREFLIGHT"; absent=False; fresh=False; installed=False; exit_state="HELD"
    def current_owner():return owner(adb,serial,int(emulator_pid),int(shell_pid),generation)
    result=current_owner()
    if result=="OWNER_EXACT":
        result="HELD_TEST_APK_FILE"
        paths=list(Path("feature-comms/build/outputs/apk/androidTest/debug").glob("*.apk"))
        if len(paths)==1 and not paths[0].is_symlink() and paths[0].is_file():result="HELD_TEST_APK_SHA"
        if result=="HELD_TEST_APK_SHA" and sha(paths[0])==pre_sha:
            result="HELD_APK_MANIFEST"
            apk=paths[0]; analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
            if manifest_ok(fixed_command([str(analyzer),"manifest","print",str(apk)])):
                check=lambda:fixed_command([adb,"-s",serial,"shell",APK_GUEST.replace("__APK_SHA__",pre_sha)],timeout=20,maximum=32)
                state=check();result=apk_hold(state)
                if state==b"APK_ABSENT\n":
                    result=current_owner()
                if state==b"APK_ABSENT\n" and result=="OWNER_EXACT":
                    result="HELD_APK_INSTALL"
                    # Existing APK only, installed into the same owned synthetic AVD.
                    try:
                        p=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(apk)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
                        if p.returncode==0:state=check();installed=state==b"APK_EXACT\n";result=apk_hold(state)
                        else:state=b""
                    except (OSError,subprocess.SubprocessError):state=b""
                if state==b"APK_EXACT\n":result=current_owner()
                if state==b"APK_EXACT\n" and result=="OWNER_EXACT":
                    result="HELD_MONITOR_START"
                    nonce=secrets.token_hex(16); env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
                    with tempfile.TemporaryDirectory(prefix="hypou-comms-isolated-",dir=os.environ["RUNNER_TEMP"]) as temp:
                        root=Path(temp); p=q=None
                        try:
                            for name,script in [("phase","monitor.py"),("exit","exit-monitor.py")]:
                                dst=root/("comms-observations.json" if name=="phase" else "comms-exit-observations.json")
                                v=subprocess.Popen([sys.executable,"-I","-B","qa/android/comms-diagnostic/"+script,adb,serial,str(dst)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env)
                                if name=="phase":p=v
                                else:q=v
                            time.sleep(1)
                            if p.poll() is None and q.poll() is None:
                                result=current_owner()
                            if p.poll() is None and q.poll() is None and result=="OWNER_EXACT":
                                am=fixed_command([adb,"-s",serial,"shell",TEST_GUEST.replace("__NONCE__",nonce)],timeout=130,maximum=64)
                                # Any output other than pre-live hold was generated only after exact absence.
                                absent=am in (b"AM_EXACT_ONE_PASS\n",b"AM_HELD\n")
                                if absent:
                                    deadline=time.monotonic()+8
                                    while q.poll() is None and time.monotonic()<deadline:time.sleep(.2)
                                    stop(p);stop(q)
                                    try:ph=phases(load(root/"comms-observations.json"),source,run)
                                    except (OSError,ValueError):ph=[]
                                    try:exit_state=exit_category(load(root/"comms-exit-observations.json"),source,run)
                                    except (OSError,ValueError):exit_state="HELD"
                                    fresh=ph[:2]==PHASE_PREFIX[:2]
                                    result=current_owner()
                                    if result=="OWNER_EXACT":result=classify(am,ph,exit_state)
                                else:result="HELD_PRELIVE_OR_TRANSPORT"
                            if result=="OWNER_EXACT":result="HELD_MONITOR_START"
                        except (OSError,subprocess.SubprocessError):result="HELD_MONITOR_START"
                        finally:stop(p);stop(q)
    if sha(receipt)!=receipt_sha:result="HELD_ORDINARY_RECEIPT_CHANGED"
    with target.open("x",encoding="utf-8") as f:
        json.dump({"schema":1,"scope":"optional-ordinary-comms-typed-result","source":source,"runId":run,
                   "runAttempt":"1","diagnosticOnly":True,"ordinaryGateValidated":False,
                   "ordinaryReceiptSha256":receipt_sha,"testMethod":CASE,"preProcessAbsentObserved":absent,"freshProcessObserved":fresh,
                   "reinstalledExactTestApk":installed,"persistentStateExplicitlyCleared":False,
                   "testMode":"TYPED_RESULT","exitObservation":exit_state,"result":result},f,separators=(",",":"));f.write("\n")
if __name__=="__main__":
    def terminate(signum, frame):raise InterruptedError("diagnostic stopped")
    signal.signal(signal.SIGTERM,terminate)
    signal.signal(signal.SIGINT,terminate)
    try:
        if len(sys.argv)==4 and sys.argv[1]=="--bind":
            if not all(re.fullmatch(r"[1-9][0-9]{0,8}",x) for x in sys.argv[2:]):
                print("HELD_HOST_BIND_TRANSPORT")
            else:print(host_binding(int(sys.argv[2]),int(sys.argv[3])))
        else:main()
    except (OSError,ValueError,KeyError,TypeError,subprocess.SubprocessError):pass
