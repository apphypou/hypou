"""One isolated original legacy throwing regression on API35_BOUNDARY; ordinary API35 failure remains visible."""
import hashlib,json,os,re,runpy,secrets,signal,subprocess,sys,tempfile,time,xml.etree.ElementTree as ET
from pathlib import Path
F=runpy.run_path("qa/android/comms-diagnostic/fresh-process.py",run_name="_owner")
PARENT="083bb498f3f051d00db067a6e1f80ba7fba7123a"
BRANCH="refs/heads/kmp-native/android-comms-legacy-boundary-diagnostic"
HOST_CLASS="app.hypou.comms.AndroidLegacyScreenMessageReadTest"
HOST_CASES=["allowedPagePreservesExactCursorAndListWithoutAnotherCall","emptyPageIsAllowedNotDenial","originalPublicGatewayThrowsAndOnlyScreenBoundaryClassifiesDenial","suspendedLegacyDenialIsClassifiedOnceAfterReturn","cancellationAndOtherFailuresStayExceptionalWithExactIdentity"]
LEGACY_CHAIN=["READY","INBOX_LATE_START","INBOX_LATE_MOUNTED","INBOX_LATE_INITIAL_VISIBLE","INBOX_LATE_READ_PENDING","INBOX_LATE_OBSOLETE_SIGNAL","INBOX_LATE_OBSOLETE_CALL_ENTER","INBOX_LATE_SECOND_READ_DENIAL","INBOX_LATE_DENIAL_CONSTRUCTED","INBOX_LATE_DENIAL_CAUGHT","INBOX_LATE_DENIAL_VISIBLE","INBOX_LATE_SUB_RETIRED","INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED","INBOX_LATE_MANUAL_RETRY","INBOX_LATE_REOPENED","INBOX_LATE_OBSOLETE_IGNORED","INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE"]
OPTIONAL_PHASES={"INBOX_LATE_OBSOLETE_CALL_RETURNED","INBOX_LATE_FIRST_SUB_CANCEL_ENTER","INBOX_LATE_FIRST_SUB_CANCEL_EXIT"}
EXCEPTIONS={"CHAT_READ_DENIED","COMPOSE_TIMEOUT","CANCELLATION","ASSERTION","OUT_OF_MEMORY","ILLEGAL_STATE","ILLEGAL_ARGUMENT","NULL_POINTER","SECURITY","LINKAGE","RUNTIME","ERROR","OTHER"}
CASE="app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"
TEST_SHA="1d0d738c4b8ab2917767b417f0e220102454710e6278d81e2395141fbc344dce"
SCREEN_SHA="5a1497346adde5797790b5551ad669109dfd821fedd9b2209c9e46a873210426"
GATEWAY_SHA="82d1d5eef51b81529dad7a295444aa6daffa58b6712e35830895cb2613c59b92"
ABSENT_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
raw=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$raw" = '|1' ] && printf 'ABSENT\n'
"""
CLEANUP={0:"VERIFIED",2:"OWNER_HELD",3:"GENERATION_HELD",4:"SIGNAL_HELD",5:"PROCESS_HELD",6:"DEVICE_LIST_HELD",7:"UNCLASSIFIED_HELD"}
def require(v):
    if not v:raise ValueError("API35_BOUNDARY legacy gate held")
def sha(p):
    require(p.is_file() and not any(q.is_symlink() for q in (p,*p.parents)))
    return F["sha"](p)
def identity():
    s=os.environ.get("GITHUB_SHA",""); r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch(r"[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch(r"[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":s,"runId":r,"runAttempt":"1","scope":"optional-legacy-throwing-read-boundary-api35",
            "case":CASE,"guestApi":35,"testTargetSdk":35,"diagnosticOnly":True,"legacyThrowingPath":True,"typedDifferentialEnabled":False,
            "ordinaryGateValidated":False,"production":False,"provider":False,"staging":False,"physical":False,
            "priorOrdinarySource":PARENT,"priorOrdinaryRun":"53030229338","priorOrdinaryArtifact":"18358220216",
            "priorOrdinaryZipSha256":"8e81ff079417ca78c94902fc760cbbe8f6ab68a51b8163893a888b969c0aaab7",
            "priorOrdinaryNativeReceiptSha256":"054c76bfe89feac772f696c0d6565140de19f8454723d57e0c785a851f29ce9a",
            "priorOrdinaryResult":"831_OF_860_NATIVE_LEGACY_HELD","priorNativeCategory":"SEGV:MAPERR:ART:ART:OTHER","priorApi34Source":"f22ea5f5b24b4c6062c0d83cae495936952d5c12","priorApi34Run":"53033157871","priorApi34Artifact":"18358372215","priorApi34ZipSha256":"548c646a492480986fe4dc2cfa0934c8c92e288950ab11e20d07157fc94c80e2","priorApi34BodyHeld":True}
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-comms-legacy-boundary-proof"
    require(p.is_absolute() and p.is_dir() and not p.is_symlink());return p
def read_json(p):
    require(p.is_file() and not p.is_symlink() and p.stat().st_size<=100000)
    return json.loads(p.read_text(encoding="utf-8"))
def write(p,j):
    require(not p.exists() and not p.is_symlink() and not p.parent.is_symlink())
    with p.open("x",encoding="utf-8") as f:json.dump(j,f,separators=(",",":"),sort_keys=True);f.write("\n")
def bound(j):
    return isinstance(j,dict) and all(j.get(k)==v for k,v in identity().items())
def bind_inputs():
    for path,h in (("feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidInboxProof.kt",TEST_SHA),("feature-comms/src/androidMain/kotlin/app/hypou/comms/CommsScreen.kt",SCREEN_SHA),("feature-comms/src/androidMain/kotlin/app/hypou/comms/AndroidCommsGateway.kt",GATEWAY_SHA),("feature-comms/src/androidMain/kotlin/app/hypou/comms/LegacyScreenMessageRead.kt","55e3d1a0716a00055d6035596d711ca8ea8789be89a4036a5d58d5ff6782b256"),("feature-comms/src/androidUnitTest/kotlin/app/hypou/comms/AndroidLegacyScreenMessageReadTest.kt","d080106837a0a3bb2b334ce9e3fe3d458c98fd94e32d5ef7b11d4030e96645c9")):
        require(sha(Path(path))==h)
    p=proof(); off=read_json(p/"legacy-boundary-off.json")
    require(off.get("scope")=="ordinary-android-compile-off" and off.get("manifestVerified") is True and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    require((off.get("artifactRows"),off.get("uniqueArtifactRows"),off.get("identicalRepeatedArtifactRows"))==(110,107,3))
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk"); require(sha(app)==off.get("apkSha256"))
    apks=list(Path("feature-comms/build/outputs/apk/androidTest/debug").glob("*.apk"));require(len(apks)==1)
    apk=apks[0]; digest=sha(apk)
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file())
    r=subprocess.run([str(analyzer),"manifest","print",str(apk)],stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=25)
    require(r.returncode==0 and 0<len(r.stdout)<=200000 and F["manifest_ok"](r.stdout))
    m=ET.fromstring(r.stdout);a="{http://schemas.android.com/apk/res/android}";require(m.findall("uses-sdk")[0].get(a+"targetSdkVersion")=="35")
    return apk, {**identity(),"testApkSha256":digest,"appSha256":sha(app),"offReceiptSha256":sha(p/"legacy-boundary-off.json"),"testManifestVerified":True,"originalTestSha256":TEST_SHA,"screenSourceSha256":SCREEN_SHA,"gatewaySourceSha256":GATEWAY_SHA}
def check_bind():
    apk,j=bind_inputs();require(read_json(proof()/"legacy-boundary-apk.json")==j);return apk,j["testApkSha256"]
def owner_api35(adb, serial, emulator_pid, shell_pid, generation):
    if serial!="emulator-5556" or os.environ.get("ANDROID_SERIAL")!=serial or any(os.environ.get(k) for k in F["ENV_NAMES"]):
        return "HELD_LOCAL_ADB"
    if generation in F["HOST_HELDS"]:return generation
    if not re.fullmatch(r"[1-9][0-9]{0,18}",generation):return "HELD_HOST_GENERATION"
    current=F["host_binding"](emulator_pid,shell_pid)
    if current in F["HOST_HELDS"]:return current
    if current!=generation:return "HELD_HOST_GENERATION"
    devices=F["fixed_command"]([adb,"devices"],maximum=128).replace(b"\r",b"")
    if devices!=b"List of devices attached\nemulator-5556\tdevice\n\n":return "HELD_DEVICE_LIST"
    def get(*args): return F["fixed_command"]([adb,"-s",serial,"shell",*args],maximum=64).replace(b"\r",b"")
    if get("getprop","ro.build.version.sdk")!=b"35\n" or get("getprop","sys.boot_completed")!=b"1\n":return "HELD_GUEST_BOOT_API"
    if get("settings","get","global","airplane_mode_on")!=b"1\n" or get("am","get-current-user")!=b"0\n":return "HELD_GUEST_OFFLINE_USER"
    avd=[get("getprop",k) for k in ("ro.boot.qemu.avd_name","ro.kernel.qemu.avd_name")]
    qemu=[get("getprop",k) for k in ("ro.boot.qemu","ro.kernel.qemu")]
    if not (all(x in (b"\n",b"hypou_native_qa\n") for x in avd) and b"hypou_native_qa\n" in avd):return "HELD_GUEST_AVD"
    if not (all(x in (b"\n",b"1\n") for x in qemu) and b"1\n" in qemu):return "HELD_GUEST_QEMU"
    return "OWNER_EXACT"

def owner(a): return owner_api35(*a)=="OWNER_EXACT"
def checked_args(argv):
    adb,serial,pid,shell,generation=argv
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation
def host_evidence():
    p=Path("feature-comms/build/test-results/testDebugUnitTest");require(p.is_dir() and not p.is_symlink())
    files=sorted(p.glob("TEST-*.xml"));require(len(files)==1 and files[0].name=="TEST-"+HOST_CLASS+".xml")
    f=files[0];digest=sha(f);raw=f.read_bytes();require(0<len(raw)<=1000000 and b"<!DOCTYPE" not in raw.upper() and b"<!ENTITY" not in raw.upper())
    root=ET.fromstring(raw);require(root.tag=="testsuite" and root.get("name")==HOST_CLASS)
    require(all(root.get(k)==v for k,v in (("tests","5"),("failures","0"),("errors","0"),("skipped","0"))))
    cases=list(root.iter("testcase"));require(len(cases)==5 and sorted(c.get("name") for c in cases)==sorted(HOST_CASES) and all(c.get("classname")==HOST_CLASS for c in cases))
    require(all(next(root.iter(k),None) is None for k in ("failure","error","skipped")))
    return {**identity(),"hostExact":5,"selected":sorted(HOST_CASES),"rawXmlSha256":digest}
def host_ok():
    try:return read_json(proof()/"legacy-boundary-host.json")==host_evidence()
    except (ValueError,OSError,KeyError,TypeError,ET.ParseError):return False
def legacy_guest(nonce):
    s=F["TEST_GUEST"]
    old=" -e hypouOwnedCommsTypedDiagnostic '__NONCE__'";focus=" -e hypouOwnedFocusDiagnostic 1"
    require(re.fullmatch("[0-9a-f]{32}",nonce) and s.count(old)==s.count(focus)==1 and s.count(CASE)==1)
    s=s.replace(old,"").replace(focus,"").replace("__NONCE__",nonce)
    require("__NONCE__" not in s and "hypouOwnedCommsTypedDiagnostic" not in s)
    return s
def phase_chain_complete(phases,errors):
    if errors or not all(x in phases for x in LEGACY_CHAIN) or not all(phases.index(a)<phases.index(b) for a,b in zip(LEGACY_CHAIN,LEGACY_CHAIN[1:])):return False
    if "INBOX_LATE_OBSOLETE_CALL_RETURNED" not in phases or not phases.index("INBOX_LATE_OBSOLETE_CALL_ENTER")<phases.index("INBOX_LATE_OBSOLETE_CALL_RETURNED")<phases.index("INBOX_LATE_FINAL_VISIBLE"):return False
    cancel=("INBOX_LATE_FIRST_SUB_CANCEL_ENTER","INBOX_LATE_FIRST_SUB_CANCEL_EXIT")
    return (all(k not in phases for k in cancel) or (all(k in phases for k in cancel) and phases.index(cancel[0])<phases.index(cancel[1])))
def phase_details(j):
    allowed=set(LEGACY_CHAIN)|OPTIONAL_PHASES
    ident=identity()
    if not isinstance(j,dict) or not F["bound"](j,ident["source"],ident["runId"],"optional-ordinary-comms-crash-diagnostic") or j.get("errors")!=[]:return [],[],False
    events=j.get("events")
    if type(events) is not list or not 1<=len(events)<=44:return [],[],False
    phases=[];errors=[]
    for i,e in enumerate(events,1):
        if type(e) is not dict or e.get("sequence")!=i:return [],[],False
        phase=e.get("phase");cat=e.get("category")
        if phase=="EXCEPTION" and cat in EXCEPTIONS:errors.append(cat)
        elif phase in allowed and cat=="NONE" and phase not in phases:phases.append(phase)
        else:return [],[],False
    if len(errors)>8 or not phases or phases[0]!="READY":return [],[],False
    complete=phase_chain_complete(phases,errors)
    return phases,errors,bool(complete and not errors)
def optional_json(p):
    try:return read_json(p)
    except (ValueError,OSError,KeyError,TypeError):return {}
def read_diagnostics(p):
    identity_now=identity();s=identity_now["source"];r=identity_now["runId"]
    phases,errors,complete=phase_details(optional_json(p/"comms-observations.json"))
    exit_j=optional_json(p/"comms-exit-observations.json")
    stock=optional_json(p/"comms-stock-observations.json")
    native=optional_json(p/"comms-native-observations.json")
    exit_lib=runpy.run_path("qa/android/comms-diagnostic/exit-monitor.py",run_name="_exit_enum")
    reason=exit_j.get("reason")
    exact=F["bound"](exit_j,s,r,"optional-ordinary-comms-guest-exit-reason") and type(reason) is str and reason in exit_lib["VALUES"] and not reason.startswith("HELD") and reason!="NO_READY"
    if not exact:reason="HELD"
    stock_ok=reason=="USER_REQUESTED" and F["bound"](stock,s,r,"optional-standalone-comms-stock-termination") and stock.get("exitReason")==reason and stock.get("stockCategory")=="FINISHED_INSTRUMENTATION"
    native_cat="NONE";native_bound=reason=="CRASH_NATIVE" and F["bound"](native,s,r,"optional-ordinary-comms-guest-native-category") and native.get("exitReason")==reason
    if native_bound:
        v=native.get("nativeCategory")
        if type(v) is str and re.fullmatch(r"NATIVE=(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE)",v) and native.get("rejectionCategory")=="NONE" and all(native.get(k)=="NONE" for k in ("timeRejectionCategory","scalarRejectionCategory","frameRejectionCategory")):native_cat=v
        else:native_cat="HELD"
    return {"phases":phases,"runnerExceptions":errors,"phaseComplete":complete,"exitReason":reason,"exitGenerationVerified":bool(exact),"stockCategory":"FINISHED_INSTRUMENTATION" if stock_ok else "NONE","nativeCategory":native_cat}
def observe(a):
    apk,digest=check_bind();require(host_ok());adb,serial,_,_,_=a
    j={**identity(),"preAbsent":False,"testApkVerified":False,"amCategory":"NOT_RUN","postAbsent":False,"sameOwnedAvdVerified":False,"phases":[],"runnerExceptions":[],"phaseComplete":False,"exitReason":"HELD","exitGenerationVerified":False,"stockCategory":"NONE","nativeCategory":"NONE"}
    def guest(s,timeout=20,maximum=64):return F["fixed_command"]([adb,"-s",serial,"shell",s],timeout=timeout,maximum=maximum)
    def installed():return guest(F["APK_GUEST"].replace("__APK_SHA__",digest),maximum=32)
    if owner(a) and installed()==b"APK_ABSENT\n" and guest(ABSENT_GUEST)==b"ABSENT\n":
        j["preAbsent"]=True
        try:
            r=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(apk)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
            if r.returncode==0 and installed()==b"APK_EXACT\n" and owner(a):
                check_bind();j["testApkVerified"]=True
                nonce=secrets.token_hex(16);env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
                with tempfile.TemporaryDirectory(prefix="hypou-legacy-boundary-",dir=os.environ["RUNNER_TEMP"]) as name:
                    p=Path(name);procs=[]
                    try:
                        for script,out in (("qa/android/comms-diagnostic/monitor.py","comms-observations.json"),("qa/android/legacy-boundary-stock-exit-monitor.py","comms-exit-observations.json")):
                            procs.append(subprocess.Popen([sys.executable,"-I","-B",script,adb,serial,str(p/out)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env))
                        time.sleep(1)
                        if all(x.poll() is None for x in procs) and owner(a) and installed()==b"APK_EXACT\n":
                            am=guest(legacy_guest(nonce),timeout=130,maximum=64)
                            j["amCategory"]={b"AM_EXACT_ONE_PASS\n":"EXACT_ONE_PASS",b"AM_HELD\n":"AM_HELD",b"PRE_LIVE_OR_HELD\n":"PRE_LIVE_OR_HELD"}.get(am,"TRANSPORT_HELD")
                            deadline=time.monotonic()+8
                            while procs[-1].poll() is None and time.monotonic()<deadline:time.sleep(.2)
                        for q in procs:F["stop"](q)
                        j.update(read_diagnostics(p))
                    finally:
                        for q in procs:F["stop"](q)
                if owner(a) and installed()==b"APK_EXACT\n":
                    check_bind()
                    j["postAbsent"]=guest(ABSENT_GUEST)==b"ABSENT\n"
                    j["sameOwnedAvdVerified"]=owner(a) and installed()==b"APK_EXACT\n"
        except (OSError,subprocess.SubprocessError,ValueError):pass
    write(proof()/"legacy-boundary-private.json",j)
    return 0 if body_pass(j) else 2
def body_pass(j):
    require(bound(j) and all(type(j.get(k)) is bool for k in ("preAbsent","testApkVerified","postAbsent","sameOwnedAvdVerified","phaseComplete","exitGenerationVerified")) and j.get("amCategory") in ("NOT_RUN","EXACT_ONE_PASS","AM_HELD","PRE_LIVE_OR_HELD","TRANSPORT_HELD"))
    reasons={"EXIT_SELF","SIGNALED","LOW_MEMORY","CRASH","CRASH_NATIVE","ANR","INITIALIZATION_FAILURE","PERMISSION_CHANGE","EXCESSIVE_RESOURCE_USAGE","USER_REQUESTED","USER_STOPPED","DEPENDENCY_DIED","OTHER","FREEZER","PACKAGE_STATE_CHANGE","PACKAGE_UPDATED"}
    require(j.get("exitReason") in reasons|{"HELD"} and j["exitGenerationVerified"]==(j["exitReason"] in reasons))
    require(j.get("stockCategory") in ("NONE","FINISHED_INSTRUMENTATION") and (j["stockCategory"]=="NONE" or j["exitReason"]=="USER_REQUESTED"))
    native=j.get("nativeCategory")
    require(type(native) is str and (native in ("NONE","HELD") or re.fullmatch(r"NATIVE=(SEGV|ABRT|BUS|ILL|FPE):(MAPERR|ACCERR|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE):(ART|LIBC|HWUI|SKIA|GRAPHICS|ANDROID_RUNTIME|OTHER|NONE)",native)))
    require(native=="NONE" or j["exitReason"]=="CRASH_NATIVE")
    phases=j.get("phases");errors=j.get("runnerExceptions")
    require(type(phases) is list and len(phases)==len(set(phases)) and set(phases)<=set(LEGACY_CHAIN)|OPTIONAL_PHASES and type(errors) is list and len(errors)<=8 and set(errors)<=EXCEPTIONS)
    complete=phase_chain_complete(phases,errors)
    require(j["phaseComplete"]==bool(complete))
    return j["amCategory"]=="EXACT_ONE_PASS" and all(j[k] for k in ("preAbsent","testApkVerified","postAbsent","sameOwnedAvdVerified","phaseComplete"))
_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p):
    if os.environ.get("ANDROID_SERIAL")!=a[1] or any(os.environ.get(k) for k in F["ENV_NAMES"]):return 6
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
        if os.environ.get("ANDROID_SERIAL")!=a[1] or any(os.environ.get(k) for k in F["ENV_NAMES"]):return 6
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        devices=F["fixed_command"]([a[0],"devices"],timeout=min(1.0,remaining),maximum=128).replace(b"\r",b"")
        if p.exists():return 5
        if time.monotonic()>deadline:return 6
        if devices==_EMPTY_DEVICES:return 0
        if devices not in _RETIRING_OWNED_DEVICES or attempt==3:return 6
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        time.sleep(min(.2,remaining))
    return 6

def cleanup(a):
    if not owner(a):return 2
    try:subprocess.run([a[0],"-s",a[1],"emu","kill"],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=10)
    except (OSError,subprocess.SubprocessError):pass
    p=Path("/proc")/str(a[2]);deadline=time.monotonic()+8
    while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():
        if F["host_binding"](a[2],a[3])!=a[4]:return 3
        try:os.kill(a[2],signal.SIGTERM)
        except OSError:return 4
        deadline=time.monotonic()+8
        while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():return 5
    return confirm_empty_after_owned_exit(a,p)
def finish(cleaned,rc):
    require(cleaned in tuple(map(str,CLEANUP)) and rc in ("0","2"))
    p=proof();j=read_json(p/"legacy-boundary-private.json");body=body_pass(j)
    j["originalLegacyBodyPass"]=bool(body);j["cleanupVerified"]=cleaned=="0";j["cleanupCategory"]=CLEANUP[int(cleaned)]
    j["valid"]=bool(body and cleaned=="0" and rc=="0" and j["exitGenerationVerified"] and j["exitReason"]=="EXIT_SELF")
    j["stockCompletionEvidence"]="EXACT_ONE_PASS_LEGACY_FINISHED_INSTRUMENTATION" if body and cleaned=="0" and rc=="0" and j["exitGenerationVerified"] and j["exitReason"]=="USER_REQUESTED" and j["stockCategory"]=="FINISHED_INSTRUMENTATION" else "NONE"
    j["ordinaryApi35Validated"]=False
    write(p/"legacy-boundary-observation.json",j)
    print("API35 original legacy boundary:", "EXACT_STRICT_PASS" if j["valid"] else "HELD")
    return 0 if j["valid"] else 2
def verify_final():
    j=read_json(proof()/"legacy-boundary-observation.json");b=body_pass(j)
    require(host_ok() and type(j.get("cleanupVerified")) is bool and j["cleanupCategory"] in CLEANUP.values() and j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED") and type(j.get("valid")) is bool and type(j.get("originalLegacyBodyPass")) is bool and j["originalLegacyBodyPass"]==b and j.get("ordinaryApi35Validated") is False)
    require(j["valid"]==bool(b and j["cleanupVerified"] and j["exitGenerationVerified"] and j["exitReason"]=="EXIT_SELF"))
    require(j["stockCompletionEvidence"]==("EXACT_ONE_PASS_LEGACY_FINISHED_INSTRUMENTATION" if b and j["cleanupVerified"] and j["exitGenerationVerified"] and j["exitReason"]=="USER_REQUESTED" and j["stockCategory"]=="FINISHED_INSTRUMENTATION" else "NONE"))
    return 0 if j["valid"] else 2
def main(args):
    identity()
    if args==["--bind-apk"]:
        _,j=bind_inputs();write(proof()/"legacy-boundary-apk.json",j);return 0
    if args==["--verify-host"]:write(proof()/"legacy-boundary-host.json",host_evidence());return 0
    if args==["--verify-final"]:return verify_final()
    if len(args)==6 and args[0] in ("--observe","--cleanup"):
        a=checked_args(args[1:]);return observe(a) if args[0]=="--observe" else cleanup(a)
    if len(args)==3 and args[0]=="--finish":return finish(args[1],args[2])
    return 7 if args[:1]==["--cleanup"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError,subprocess.SubprocessError):sys.exit(7 if sys.argv[1:2]==["--cleanup"] else 2)
