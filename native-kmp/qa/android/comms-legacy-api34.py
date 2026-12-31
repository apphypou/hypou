"""One isolated original legacy throwing regression on API34; ordinary API35 failure remains visible."""
import hashlib,json,os,re,runpy,signal,subprocess,sys,time,xml.etree.ElementTree as ET
from pathlib import Path
F=runpy.run_path("qa/android/comms-diagnostic/fresh-process.py",run_name="_owner")
PARENT="083bb498f3f051d00db067a6e1f80ba7fba7123a"
BRANCH="refs/heads/kmp-native/android-comms-legacy-api34-diagnostic"
CASE="app.hypou.comms.AndroidInboxProof#lateReadCannotClearDenialAndRealtimeRecoversAfterManualRetry"
TEST_SHA="1d0d738c4b8ab2917767b417f0e220102454710e6278d81e2395141fbc344dce"
SCREEN_SHA="621fa78484648cf35d71ce06615cd855a4119a96f5c0d654110f0e7feca2f4f6"
GATEWAY_SHA="82d1d5eef51b81529dad7a295444aa6daffa58b6712e35830895cb2613c59b92"
ABSENT_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
raw=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$raw" = '|1' ] && printf 'ABSENT\n'
"""
CLEANUP={0:"VERIFIED",2:"OWNER_HELD",3:"GENERATION_HELD",4:"SIGNAL_HELD",5:"PROCESS_HELD",6:"DEVICE_LIST_HELD",7:"UNCLASSIFIED_HELD"}
def require(v):
    if not v:raise ValueError("API34 legacy gate held")
def sha(p):
    require(p.is_file() and not any(q.is_symlink() for q in (p,*p.parents)))
    return F["sha"](p)
def identity():
    s=os.environ.get("GITHUB_SHA",""); r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch(r"[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch(r"[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":s,"runId":r,"runAttempt":"1","scope":"optional-legacy-throwing-read-api34-comparison",
            "case":CASE,"guestApi":34,"testTargetSdk":35,"diagnosticOnly":True,"legacyThrowingPath":True,"typedDifferentialEnabled":False,
            "ordinaryGateValidated":False,"production":False,"provider":False,"staging":False,"physical":False,
            "priorOrdinarySource":PARENT,"priorOrdinaryRun":"53030229338","priorOrdinaryArtifact":"18358220216",
            "priorOrdinaryZipSha256":"8e81ff079417ca78c94902fc760cbbe8f6ab68a51b8163893a888b969c0aaab7",
            "priorOrdinaryNativeReceiptSha256":"054c76bfe89feac772f696c0d6565140de19f8454723d57e0c785a851f29ce9a",
            "priorOrdinaryResult":"831_OF_860_NATIVE_LEGACY_HELD","priorNativeCategory":"SEGV:MAPERR:ART:ART:OTHER"}
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-comms-legacy-api34-proof"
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
    for path,h in (("feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/AndroidInboxProof.kt",TEST_SHA),("feature-comms/src/androidMain/kotlin/app/hypou/comms/CommsScreen.kt",SCREEN_SHA),("feature-comms/src/androidMain/kotlin/app/hypou/comms/AndroidCommsGateway.kt",GATEWAY_SHA)):
        require(sha(Path(path))==h)
    p=proof(); off=read_json(p/"api34-off.json")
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
    return apk, {**identity(),"testApkSha256":digest,"appSha256":sha(app),"offReceiptSha256":sha(p/"api34-off.json"),"testManifestVerified":True,"originalTestSha256":TEST_SHA,"screenSourceSha256":SCREEN_SHA,"gatewaySourceSha256":GATEWAY_SHA}
def check_bind():
    apk,j=bind_inputs();require(read_json(proof()/"api34-apk.json")==j);return apk,j["testApkSha256"]
def owner_api34(adb, serial, emulator_pid, shell_pid, generation):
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
    if get("getprop","ro.build.version.sdk")!=b"34\n" or get("getprop","sys.boot_completed")!=b"1\n":return "HELD_GUEST_BOOT_API"
    if get("settings","get","global","airplane_mode_on")!=b"1\n" or get("am","get-current-user")!=b"0\n":return "HELD_GUEST_OFFLINE_USER"
    avd=[get("getprop",k) for k in ("ro.boot.qemu.avd_name","ro.kernel.qemu.avd_name")]
    qemu=[get("getprop",k) for k in ("ro.boot.qemu","ro.kernel.qemu")]
    if not (all(x in (b"\n",b"hypou_native_qa\n") for x in avd) and b"hypou_native_qa\n" in avd):return "HELD_GUEST_AVD"
    if not (all(x in (b"\n",b"1\n") for x in qemu) and b"1\n" in qemu):return "HELD_GUEST_QEMU"
    return "OWNER_EXACT"

def owner(a): return owner_api34(*a)=="OWNER_EXACT"
def checked_args(argv):
    adb,serial,pid,shell,generation=argv
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation
def legacy_guest():
    s=F["TEST_GUEST"]
    old=" -e hypouOwnedCommsDiagnostic '__NONCE__' -e hypouOwnedCommsTypedDiagnostic '__NONCE__' -e hypouOwnedCommsExitDiagnostic 1 -e hypouOwnedFocusDiagnostic 1"
    require(s.count(old)==1 and s.count(CASE)==1)
    s=s.replace(old,"")
    require("__NONCE__" not in s and "hypouOwnedCommsTypedDiagnostic" not in s)
    return s
def observe(a):
    apk,digest=check_bind();adb,serial,_,_,_=a
    j={**identity(),"preAbsent":False,"testApkVerified":False,"amCategory":"NOT_RUN","postAbsent":False,"sameOwnedAvdVerified":False}
    def guest(s,timeout=20,maximum=64):return F["fixed_command"]([adb,"-s",serial,"shell",s],timeout=timeout,maximum=maximum)
    def installed():return guest(F["APK_GUEST"].replace("__APK_SHA__",digest),maximum=32)
    if owner(a) and installed()==b"APK_ABSENT\n" and guest(ABSENT_GUEST)==b"ABSENT\n":
        j["preAbsent"]=True
        try:
            r=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(apk)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
            if r.returncode==0 and installed()==b"APK_EXACT\n" and owner(a):
                check_bind();j["testApkVerified"]=True
                am=guest(legacy_guest(),timeout=130,maximum=64)
                j["amCategory"]={b"AM_EXACT_ONE_PASS\n":"EXACT_ONE_PASS",b"AM_HELD\n":"AM_HELD",b"PRE_LIVE_OR_HELD\n":"PRE_LIVE_OR_HELD"}.get(am,"TRANSPORT_HELD")
                if owner(a) and installed()==b"APK_EXACT\n":
                    check_bind()
                    j["postAbsent"]=guest(ABSENT_GUEST)==b"ABSENT\n"
                    j["sameOwnedAvdVerified"]=owner(a) and installed()==b"APK_EXACT\n"
        except (OSError,subprocess.SubprocessError,ValueError):pass
    write(proof()/"api34-private.json",j)
    return 0 if body_pass(j) else 2
def body_pass(j):
    require(bound(j) and all(type(j.get(k)) is bool for k in ("preAbsent","testApkVerified","postAbsent","sameOwnedAvdVerified")) and j.get("amCategory") in ("NOT_RUN","EXACT_ONE_PASS","AM_HELD","PRE_LIVE_OR_HELD","TRANSPORT_HELD"))
    return j["amCategory"]=="EXACT_ONE_PASS" and all(j[k] for k in ("preAbsent","testApkVerified","postAbsent","sameOwnedAvdVerified"))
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
    p=proof();j=read_json(p/"api34-private.json");body=body_pass(j)
    j["originalLegacyBodyPass"]=bool(body);j["cleanupVerified"]=cleaned=="0";j["cleanupCategory"]=CLEANUP[int(cleaned)]
    j["valid"]=bool(body and cleaned=="0" and rc=="0");j["api35Validated"]=False;j["nativeAttributionEvaluated"]=False
    write(p/"api34-observation.json",j)
    print("API34 original legacy comparison:", "EXACT_ONE_PASS" if j["valid"] else "HELD")
    return 0 if j["valid"] else 2
def verify_final():
    j=read_json(proof()/"api34-observation.json");b=body_pass(j)
    require(type(j.get("cleanupVerified")) is bool and j["cleanupCategory"] in CLEANUP.values() and j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED") and type(j.get("valid")) is bool and type(j.get("originalLegacyBodyPass")) is bool and j["originalLegacyBodyPass"]==b and j.get("api35Validated") is False and j.get("nativeAttributionEvaluated") is False)
    require(j["valid"]==(b and j["cleanupVerified"]))
    return 0 if j["valid"] else 2
def main(args):
    identity()
    if args==["--bind-apk"]:
        _,j=bind_inputs();write(proof()/"api34-apk.json",j);return 0
    if args==["--verify-final"]:return verify_final()
    if len(args)==6 and args[0] in ("--observe","--cleanup"):
        a=checked_args(args[1:]);return observe(a) if args[0]=="--observe" else cleanup(a)
    if len(args)==3 and args[0]=="--finish":return finish(args[1],args[2])
    return 7 if args[:1]==["--cleanup"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError,subprocess.SubprocessError):sys.exit(7 if sys.argv[1:2]==["--cleanup"] else 2)
