"""Standalone synthetic diagnostic; never an ordinary test or production gate."""
import hashlib, json, os, re, runpy, secrets, signal, subprocess, sys, tempfile, time
from pathlib import Path

ROOT=Path("qa/android/comms-diagnostic")
F=runpy.run_path(str(ROOT/"fresh-process.py"))
EVIDENCE=ROOT/"standalone/historical-evidence.json"
EVIDENCE_SHA="12b28afa5d19518391c178a4fa1578e28534bc00320a4728b082490e5fe330cb"
PARENT="f21b48020fb49d128759868a9dbc52825f9ebfa3"
PREVIOUS="85d59d469f35fa7341496e5d47f729094c683e70"
REA="e908dd046e345423bd87589f45a1b3483efad8e512c58c3da0670d39ed870835"
RAW_HASHES=(REA,"33b363576cb8d9eb8b157e258f4808f7c34e9ea96f114e44d5e02097de4ec4d3",
"e69e23de2689e5667c97db448f0a3ff83bdf3efd62a5a38ee203c49ac78cf170","ffe3c8e9fc0a62c367cdf28ff1958d33b94f249bb701423d7a558c41535b37b8")
PRIOR={"source":PREVIOUS,"run":"52887832822","job":"163732283710","artifact":"18298752739",
"zipSha256":"5895951be7ea5584026f10e530640a7d825d92d9c58ff7d9db388cffc6f799d4","phaseSha256":"0f0925b91472a2cf6145f765d1e01754dc3f38852802aa33eca6214b35f265fb"}
CURRENT={"source":PARENT,"run":"52891966724","job":"163745901682","artifact":"18301135603",
"zipSha256":"163be89ea2d0a1b56ea28991cc2b02efdcb3d5decfab81e183d7d579795e6789","phaseSha256":"9100121b1fe8f1b402eb3f51833a73d2925e286977b9f0ec567e083dab6448e5"}
PROJECTION=["READY","STATUS_DENIAL_START","STATUS_DENIAL_END","RESTORED_START","RESTORED_JOURNAL","RESTORED_MOUNTED","RESTORED_CLOSED_VERIFIED","RESTORED_CLOSED_RECHECKED","RESTORED_OPEN_CONFIRMED","RESTORED_RETRY_DISPATCH","RESTORED_EXACT_RECEIPT","RESTORED_FINAL_VISIBLE","TERMS_DENIAL_START","TERMS_DENIAL_END"]+F["PHASE_AFTER_CONSTRUCTION"][1:]
def digest(s):
    return hashlib.sha256(s.encode("utf-8")).hexdigest()
def history_ok(e,inventory):
    try:
        if set(e)!={"schema","prior","current","phaseProjection","raw"} or type(e["schema"]) is not int or e["schema"]!=1:return False
        if e["prior"]!=PRIOR or e["current"]!=CURRENT or e["phaseProjection"]!=PROJECTION:return False
        raw=e["raw"]
        if type(raw) is not list or len(raw)!=4 or tuple(digest(r) for r in raw)!=RAW_HASHES:return False
        j,x,y,z=map(json.loads,raw)
        if not F["exact_failure"](j,inventory):return False
        if not F["exact_native"](x,PREVIOUS,PRIOR["run"]):return False
        if not F["bound"](y,PREVIOUS,PRIOR["run"],"optional-ordinary-comms-fresh-process"):return False
        if y.get("ordinaryReceiptSha256")!=REA or y.get("testMethod")!=F["CASE"] or y.get("result")!="ISOLATED_NATIVE_AFTER_DENIAL_CONSTRUCTION":return False
        if any(y.get(k) is not True for k in ("preProcessAbsentObserved","freshProcessObserved","reinstalledExactTestApk")) or y.get("persistentStateExplicitlyCleared") is not False:return False
        if not F["bound"](z,PARENT,CURRENT["run"],"optional-ordinary-comms-guest-exit-reason") or z.get("reason")!="HELD_PID_POLL_AMBIGUOUS":return False
        return F["exact_prior_denial_phase"](PROJECTION)
    except (KeyError,TypeError,ValueError,AttributeError):return False
def verify_history():
    i=Path("qa/android/expected-instrumentation.json")
    return F["sha"](EVIDENCE)==EVIDENCE_SHA and F["sha"](i)==F["INVENTORY"] and history_ok(F["load"](EVIDENCE),F["load"](i))
def compile_off_ok():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-proof"
    j=F["load"](p/"ordinary-off.json")
    apk=p/"Hypou-offline-debug.apk"
    return (j.get("scope")=="ordinary-android-compile-off" and j.get("manifestVerified") is True and
        all(j.get(k) is False for k in ("staging","providerConfig","appLaunchedByThisCheck","fcmSdkResolved","voiceSdkResolved")) and
        [j.get(k) for k in ("artifactRows","uniqueArtifactRows","identicalRepeatedArtifactRows")]==[110,107,3] and
        apk.is_file() and not apk.is_symlink() and F["sha"](apk)==j.get("apkSha256"))
def source_run():
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    if os.environ.get("GITHUB_REPOSITORY")!="apphypou/hypou" or os.environ.get("GITHUB_REF")!="refs/heads/kmp-native/android-comms-typed-diagnostic" or os.environ.get("GITHUB_RUN_ATTEMPT")!="1":raise ValueError("scope")
    if not re.fullmatch(r"[0-9a-f]{40}",source) or not re.fullmatch(r"[1-9][0-9]{0,20}",run):raise ValueError("binding")
    return source,run
def owner_args(args):
    adb,serial,epid,spid,generation=args
    if not Path(adb).is_absolute() or not all(re.fullmatch(r"[1-9][0-9]{0,8}",p) for p in (epid,spid)) or not re.fullmatch(r"[1-9][0-9]{0,18}",generation):raise ValueError("owner")
    return adb,serial,int(epid),int(spid),generation
def owner(a):
    return F["owner"](*a)=="OWNER_EXACT"
def adb_fixed(a,script,timeout=20,maximum=64):
    return F["fixed_command"]([a[0],"-s",a[1],"shell",script],timeout=timeout,maximum=maximum)
ABSENCE=r"""exec 2>/dev/null
export LC_ALL=C
raw=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$raw" = '|1' ] && printf 'ABSENT_EXACT\n'
"""
def exact_absent(a):
    return owner(a) and adb_fixed(a,ABSENCE,maximum=32)==b"ABSENT_EXACT\n" and owner(a)
def local_apk():
    paths=list(Path("feature-comms/build/outputs/apk/androidTest/debug").glob("*.apk"))
    if len(paths)!=1 or paths[0].is_symlink() or not paths[0].is_file():raise ValueError("apk")
    apk=paths[0]
    p=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    if not F["manifest_ok"](F["fixed_command"]([str(p),"manifest","print",str(apk)])):raise ValueError("manifest")
    return apk,F["sha"](apk)
def ensure_apk(a,apk,sha):
    # Same exact owned package, no data clear, force-stop or foreign process cleanup.
    if not owner(a) or F["sha"](apk)!=sha or not exact_absent(a):return False
    check=lambda:adb_fixed(a,F["APK_GUEST"].replace("__APK_SHA__",sha),maximum=32)
    state=check()
    if state==b"APK_ABSENT\n":
        if not owner(a) or not exact_absent(a) or F["sha"](apk)!=sha:return False
        try:
            p=subprocess.run([a[0],"-s",a[1],"install","-t","--user","0",str(apk)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
            if p.returncode:return False
        except (OSError,subprocess.SubprocessError):return False
        state=check()
    return state==b"APK_EXACT\n" and F["sha"](apk)==sha and exact_absent(a)
def test_script(mode,nonce):
    if mode not in ("LEGACY","TYPED") or not re.fullmatch(r"[0-9a-f]{32}",nonce):raise ValueError("mode")
    s=F["TEST_GUEST"]; anchor=" -e hypouOwnedCommsTypedDiagnostic '__NONCE__'"
    if s.count(anchor)!=1:raise ValueError("anchor")
    if mode=="LEGACY":s=s.replace(anchor,"")
    return s.replace("__NONCE__",nonce)
AM={b"AM_EXACT_ONE_PASS\n":"EXACT_ONE_PASS",b"AM_HELD\n":"HELD"}
def case_outcome(mode,am,ph,ex):
    if mode=="TYPED":return F["classify"](am,ph,ex)
    if am==b"AM_HELD\n" and ph==F["PHASE_AFTER_CONSTRUCTION"] and ex=="NATIVE_CRASH":return "LEGACY_NATIVE_EXACT"
    if ph[:2]==F["PHASE_PREFIX"][:2] and am in AM:return "LEGACY_NOT_EXACT_OR_HELD"
    return "HELD_UNBOUND_TEST"
def can_compare(legacy):
    return legacy["outcome"]=="LEGACY_NATIVE_EXACT"
def can_try_typed(legacy):
    return legacy["preAbsent"] and legacy["freshBound"] and legacy["postAbsent"] and legacy["ownerVerified"] and legacy["postApk"] in ("EXACT","ABSENT") and legacy["am"] in AM.values()
def final_result(legacy,typed):
    if not can_try_typed(legacy) or typed["outcome"]=="NOT_EXECUTED":return "HELD_TYPED_NOT_EXECUTED"
    if typed["outcome"]=="TYPED_EXACT_ONE_COMPLETED" and typed["preAbsent"] and typed["freshBound"] and typed["ownerVerified"] and typed["postAbsent"] and typed["postApk"]=="EXACT":
        return "COMPARATIVE_TYPED_COMPLETED" if can_compare(legacy) else "EXPLORATORY_TYPED_COMPLETED"
    return "TYPED_NOT_COMPLETED"
def blank(mode,outcome="NOT_EXECUTED"):
    return {"mode":mode,"outcome":outcome,"am":"NOT_OBSERVED","exit":"HELD","processGenerationProof":"HELD","preAbsent":False,"freshBound":False,"postAbsent":False,"postApk":"HELD","ownerVerified":False}
def run_case(a,apk,sha,mode,nonce,source,run,root):
    result=blank(mode,"HELD_PREFLIGHT")
    if not ensure_apk(a,apk,sha):return result
    p=q=None
    try:
        env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
        for name,script in [("phase","monitor.py"),("exit","exit-monitor.py")]:
            out=root/("comms-observations.json" if name=="phase" else "comms-exit-observations.json")
            v=subprocess.Popen([sys.executable,"-I","-B",str(ROOT/script),a[0],a[1],str(out)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env)
            if name=="phase":p=v
            else:q=v
        time.sleep(1)
        if p.poll() is not None or q.poll() is not None or not owner(a) or not exact_absent(a) or F["sha"](apk)!=sha:return result
        am=adb_fixed(a,test_script(mode,nonce),timeout=130,maximum=64)
        if am not in AM:return result
        result["preAbsent"]=True;result["am"]=AM[am]
        deadline=time.monotonic()+8
        while q.poll() is None and time.monotonic()<deadline:time.sleep(.2)
        F["stop"](p);F["stop"](q)
        try:ph=F["phases"](F["load"](root/"comms-observations.json"),source,run)
        except (OSError,ValueError):ph=[]
        try:ex=F["exit_category"](F["load"](root/"comms-exit-observations.json"),source,run)
        except (OSError,ValueError):ex="HELD"
        result["exit"]=ex;result["processGenerationProof"]="VERIFIED" if ex in ("NATIVE_CRASH","EXIT_SELF","OTHER_FIXED_EXIT") else "HELD"
        result["freshBound"]=ph[:2]==F["PHASE_PREFIX"][:2]
        result["ownerVerified"]=owner(a)
        result["postAbsent"]=exact_absent(a) and F["sha"](apk)==sha
        if result["postAbsent"] and owner(a):
            post=adb_fixed(a,F["APK_GUEST"].replace("__APK_SHA__",sha),maximum=32)
            result["postApk"]={b"APK_EXACT\n":"EXACT",b"APK_ABSENT\n":"ABSENT"}.get(post,"HELD")
        result["ownerVerified"]=result["ownerVerified"] and owner(a)
        result["outcome"]=case_outcome(mode,am,ph,ex) if result["ownerVerified"] else "HELD_OWNER_CHANGED"
        return result
    except (OSError,ValueError,subprocess.SubprocessError):
        return result
    finally:
        F["stop"](p);F["stop"](q)
def private_dir():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-standalone-private"
    if p.is_symlink() or not p.is_dir():raise ValueError("private")
    return p
def write(path,data):
    with path.open("x",encoding="utf-8") as f:json.dump(data,f,separators=(",",":"));f.write("\n")
def run_pair(n1,n2,run,gate):
    legacy=blank("LEGACY");typed=blank("TYPED")
    if not all(re.fullmatch(r"[0-9a-f]{32}",n) for n in (n1,n2)) or n1==n2:return legacy,typed,False
    legacy=run("LEGACY",n1)
    if can_try_typed(legacy) and gate():typed=run("TYPED",n2)
    return legacy,typed,True
def observe(a):
    source,run=source_run()
    if not verify_history() or not compile_off_ok() or not owner(a):return 2
    apk,sha=local_apk()
    with tempfile.TemporaryDirectory(prefix="pair-",dir=private_dir()) as t:
        d=Path(t)
        def run_case_bound(mode,nonce):
            root=d/mode.lower();root.mkdir()
            return run_case(a,apk,sha,mode,nonce,source,run,root)
        def gate():return owner(a) and exact_absent(a) and F["sha"](apk)==sha
        legacy,typed,distinct=run_pair(secrets.token_hex(16),secrets.token_hex(16),run_case_bound,gate)
        if not distinct:return 2
    result=final_result(legacy,typed)
    report={"schema":1,"scope":"optional-standalone-comms-typed-result","source":source,"runId":run,"runAttempt":"1","diagnosticOnly":True,"ordinaryGateValidated":False,
        "production":False,"provider":False,"physical":False,"trancheBAllowed":False,"persistentStateExplicitlyCleared":False,
        "historicalSource":PARENT,"priorNativeEvidenceSha256":PRIOR["zipSha256"],"latestMandatoryEvidenceSha256":CURRENT["zipSha256"],"historicalInstrumentationSha256":REA,
        "testMethod":F["CASE"],"apkSha256":sha,"distinctNonceInvocationsVerified":distinct and legacy["preAbsent"] and typed["preAbsent"],
        "sameOwnedAvdVerified":legacy["ownerVerified"] and typed["ownerVerified"] and owner(a),"legacy":legacy,"typed":typed,"result":result}
    if not report["sameOwnedAvdVerified"] and report["result"]=="COMPARATIVE_TYPED_COMPLETED":report["result"]="HELD_FINAL_OWNER"
    write(private_dir()/"observation.json",report)
    return 0
def cleanup(a):
    # Preserve original emulator cleanup transport; require exact owner before it.
    if not owner(a):return 2
    try:
        subprocess.run([a[0],"-s",a[1],"emu","kill"],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=10)
    except (OSError,subprocess.SubprocessError):pass
    p=Path("/proc")/str(a[2]);deadline=time.monotonic()+8
    while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():
        if F["host_binding"](a[2],a[3])!=a[4]:return 2
        try:os.kill(a[2],signal.SIGTERM)
        except OSError:return 2
        deadline=time.monotonic()+8
        while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():return 2
    return 0 if F["fixed_command"]([a[0],"devices"],maximum=128).replace(b"\r",b"")==b"List of devices attached\n\n" else 2
def finish(cleaned,rc):
    source,run=source_run()
    if cleaned not in ("0","2") or rc not in ("0","2"):return 2
    out=Path(os.environ["RUNNER_TEMP"])/"hypou-standalone-receipt.json"
    try:r=F["load"](private_dir()/"observation.json")
    except (OSError,ValueError):
        r={"schema":1,"scope":"optional-standalone-comms-typed-result","source":source,"runId":run,"runAttempt":"1","diagnosticOnly":True,"ordinaryGateValidated":False,"production":False,"provider":False,"physical":False,"trancheBAllowed":False,"result":"HELD_NO_OBSERVATION"}
    if r.get("source")!=source or r.get("runId")!=run or r.get("ordinaryGateValidated") is not False or r.get("trancheBAllowed") is not False:return 2
    r["cleanupVerified"]=cleaned=="0"
    if cleaned!="0":r["result"]="HELD_CLEANUP"
    write(out,r)
    return 0 if rc=="0" and cleaned=="0" and r["result"]=="COMPARATIVE_TYPED_COMPLETED" and r.get("sameOwnedAvdVerified") is True and r.get("distinctNonceInvocationsVerified") is True else 2
def main(argv):
    if argv==["--history"]:return 0 if verify_history() else 2
    if len(argv)==6 and argv[0] in ("--observe","--cleanup"):
        a=owner_args(argv[1:])
        return observe(a) if argv[0]=="--observe" else cleanup(a)
    if len(argv)==3 and argv[0]=="--finish":return finish(*argv[1:])
    return 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (OSError,ValueError,KeyError,AttributeError,TypeError,subprocess.SubprocessError):sys.exit(2)
