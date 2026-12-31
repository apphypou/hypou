"""One exact fresh readability case, separate diagnostic only; no full116 accounting."""
import hashlib,json,os,re,runpy,secrets,signal,subprocess,sys,tempfile,time
from pathlib import Path
ROOT=Path("qa/android")
HERE=ROOT/"readability-single"
F=runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_owner")
T=runpy.run_path(str(ROOT/"feature-targeted116.py"),run_name="_cleanup")
L=runpy.run_path(str(HERE/"listener-monitor.py"),run_name="_listener")
PARENT="69bed06bf820bbbb50e72add1256af5921e0d84b"
BRANCH="refs/heads/kmp-native/android-feature-readability-diagnostic"
CASE="app.hypou.comms.ChatMessageReadabilityUiTest#renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus"
CLASS,METHOD=CASE.split("#")
LISTENER="app.hypou.comms.HypouReadabilitySingleListener"
PACKAGE=F["PACKAGE"];RUNNER=F["RUNNER"]
SCOPE="optional-android-readability-single"
HISTORY="3d5c0e8ba2032e0d853f4fee01ce8aa67987209e684ae551f3f36189226a0b35"
TEST_SOURCE_SHA="1292e91a1706721572297efebaa921ecac533511e5be4623579259dc6b46847f"
PRODUCT_SHA="75ad66703664d450124a17c8f504a24b8caa4cb9af1c26d6a524bf6326acd613"
DEFINITE=frozenset("""EXIT_SELF SIGNALED LOW_MEMORY CRASH CRASH_NATIVE ANR
INITIALIZATION_FAILURE PERMISSION_CHANGE EXCESSIVE_RESOURCE_USAGE USER_REQUESTED
USER_STOPPED DEPENDENCY_DIED OTHER FREEZER PACKAGE_STATE_CHANGE PACKAGE_UPDATED""".split())
HELD_EXIT=frozenset("""HELD_UNKNOWN HELD_HEADER HELD_PACKAGE HELD_RECORD HELD_TIMESTAMP HELD_PROCESS
HELD_MATCH_REASON HELD_MULTIPLE HELD_CLOCK HELD_UNKNOWN_OUTPUT HELD_NO_MATCH HELD_READY NO_READY
HELD_PID_INITIAL_ABSENT HELD_PID_INITIAL_AMBIGUOUS HELD_PID_POLL_AMBIGUOUS HELD_PID_CHANGED
HELD_START HELD_START_CHANGED HELD_TIME HELD_TIMEOUT HELD_DUMP HELD_OVERSIZE HELD_RECHECK
HELD_GUEST_OUTPUT HELD_UNAVAILABLE HELD_WATCH_STOPPED""".split())
RUNNER_FAILURES=frozenset("""CHAT_READ_DENIED COMPOSE_TIMEOUT CANCELLATION ASSERTION OUT_OF_MEMORY
ILLEGAL_STATE ILLEGAL_ARGUMENT NULL_POINTER SECURITY LINKAGE RUNTIME ERROR OTHER""".split())
CLEANUP={0:"VERIFIED",2:"OWNER_HELD",3:"GENERATION_HELD",4:"SIGNAL_HELD",5:"PROCESS_HELD",6:"DEVICE_LIST_HELD",7:"UNCLASSIFIED_HELD"}

def require(ok):
    if not ok:raise ValueError("readability gate held")
def replace_one(s,a,b,n=1):
    require(s.count(a)==n)
    return s.replace(a,b)
def test_guest():
    s=F["TEST_GUEST"]
    s=replace_one(s,F["CLASS"],CLASS,2)
    s=replace_one(s,F["METHOD"],METHOD,2)
    s=replace_one(s,"-e hypouOwnedCommsTypedDiagnostic '__NONCE__'", "-e listener "+LISTENER+" -e hypouOwnedReadabilityDiagnostic '__NONCE__'")
    s=replace_one(s," -e hypouOwnedFocusDiagnostic 1","")
    require("hypouOwnedCommsTypedDiagnostic" not in s and s.count(CASE)==1 and s.count("__NONCE__")==2)
    return s
TEST_GUEST=test_guest()

def source_run():
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch(r"[0-9a-f]{40}",source) and re.fullmatch(r"[1-9][0-9]{0,20}",run) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1")
    require(os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return source,run
def identity():
    s,r=source_run()
    return {"schema":1,"source":s,"runId":r,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,
        "ordinaryGateValidated":False,"full116GateValidated":False,"production":False,"provider":False,
        "staging":False,"physical":False,"testMethod":CASE,"priorFull116ReceiptSha256":HISTORY}
def bound_local(j):
    i=identity();return isinstance(j,dict) and all(j.get(k)==v for k,v in i.items())
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-readability-proof"
    require(p.is_absolute() and p.is_dir() and not p.is_symlink());return p
def write(path,j):
    require(path.parent.is_dir() and not path.parent.is_symlink() and not path.exists() and not path.is_symlink())
    with path.open("x",encoding="utf-8") as f:json.dump(j,f,sort_keys=True,separators=(",",":"));f.write("\n")
def checked_file(p):
    require(p.is_file() and not any(x.is_symlink() for x in (p,*p.parents)));return p
def sha(p):return F["sha"](checked_file(p))
def apk():
    p=T["apk_path"]("feature-comms")
    checked_file(p);return p
def off_app():
    j=F["load"](proof()/"readability-off.json")
    require(j.get("manifestVerified") is True and all(j.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    a=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(a)==j.get("apkSha256"))
    return j,a
def local_bind():
    test=Path("feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/ChatMessageReadabilityUiTest.kt")
    product=Path("feature-comms/src/androidMain/kotlin/app/hypou/comms/ChatMessagePresentation.kt")
    require(sha(test)==TEST_SOURCE_SHA and sha(product)==PRODUCT_SHA)
    _,a=off_app();p=apk()
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file())
    raw=T["fixed_capture"]([str(analyzer),"manifest","print",str(p)])
    m=T["manifest_ok"](raw,"feature-comms")
    require(m["minSdk"]==24 and m["targetSdk"]==35 and m["package"]==PACKAGE and m["targetPackage"]==PACKAGE and m["runner"]==RUNNER)
    write(proof()/"readability-apk.json",{**identity(),"appSha256":sha(a),"testApkSha256":sha(p),
        "offReceiptSha256":sha(proof()/"readability-off.json"),"testSourceSha256":TEST_SOURCE_SHA,"presentationSourceSha256":PRODUCT_SHA,"manifest":m})
    print("READABILITY_TEST_APK_TARGET35_VERIFIED")
def check_bind():
    j=F["load"](proof()/"readability-apk.json");_,a=off_app();p=apk()
    require(bound_local(j) and j.get("appSha256")==sha(a) and j.get("testApkSha256")==sha(p) and
        j.get("offReceiptSha256")==sha(proof()/"readability-off.json") and
        j.get("testSourceSha256")==TEST_SOURCE_SHA and j.get("presentationSourceSha256")==PRODUCT_SHA)
    require(j.get("manifest")=={"package":PACKAGE,"targetPackage":PACKAGE,"runner":RUNNER,"minSdk":24,"targetSdk":35})
    return p,j["testApkSha256"]
def args_checked(a):return T["owner_args"](*a)
def owner(a):return F["owner"](*a)=="OWNER_EXACT"

def listener_receipt(j,nonce,s,r):
    if not F["bound"](j,s,r,"optional-readability-junit-listener") or j.get("errors")!=[]:return "HELD","NONE",False
    events=j.get("events",[])
    if type(events) is not list or not events or len(events)>5:return "HELD","NONE",False
    o=L["Observer"](nonce.encode("ascii"))
    for n,e in enumerate(events,1):
        if type(e) is not dict or set(e)!={"sequence","phase","category"} or type(e["sequence"]) is not int or e["sequence"]!=n:return "HELD","NONE",False
        try:row=o.prefix+L["TARGET"]+b":"+e["phase"].encode("ascii")+b":"+e["category"].encode("ascii")
        except (AttributeError,UnicodeError):return "HELD","NONE",False
        if not o.accept(row):return "HELD","NONE",False
    p=[x["phase"] for x in events]
    started="TEST_STARTED" in p
    fail=next((x["category"] for x in events if x["phase"]=="TEST_FAILURE"),"NONE")
    if p==["READY","TEST_STARTED","TEST_FINISHED","RUN_EXACT_ONE_PASS"]:return "EXACT_ONE_PASS","NONE",True
    if p==["READY","TEST_STARTED","TEST_FAILURE","TEST_FINISHED","RUN_EXACT_ONE_FAIL"]:return "EXACT_ONE_FAILURE",fail,True
    if "ASSUMPTION" in p:return "ASSUMPTION_HELD","NONE",started
    if "IGNORED" in p:return "IGNORED_HELD","NONE",started
    if started:return "STARTED_PARTIAL",fail,True
    return "READY_NO_START","NONE",False

def runner_receipt(j,s,r):
    if not F["bound"](j,s,r,"optional-ordinary-comms-crash-diagnostic") or j.get("errors")!=[]:return "HELD","NONE"
    ev=j.get("events",[])
    if type(ev) is not list or len(ev)<1 or len(ev)>9:return "HELD","NONE"
    for n,e in enumerate(ev,1):
        if type(e) is not dict or type(e.get("sequence")) is not int or e.get("sequence")!=n:return "HELD","NONE"
        if n==1:
            if e.get("phase")!="READY" or e.get("category")!="NONE":return "HELD","NONE"
        elif e.get("phase")!="EXCEPTION" or e.get("category") not in RUNNER_FAILURES:return "HELD","NONE"
    return ("READY_NO_EXCEPTION","NONE") if len(ev)==1 else ("EXCEPTION",ev[1]["category"])
def exit_receipt(j,s,r):
    if not F["bound"](j,s,r,"optional-ordinary-comms-guest-exit-reason"):return "HELD_UNCLASSIFIED",False
    reason=j.get("reason")
    if type(reason) is not str:return "HELD_UNCLASSIFIED",False
    if reason in DEFINITE:return reason,True
    if reason in HELD_EXIT:return reason,False
    return "HELD_UNCLASSIFIED",False
def read_private(path):
    try:return F["load"](path)
    except (ValueError,OSError,TypeError):return {}
def classify(am,lstatus,rstatus,exit_reason,started,absent,owner_ok,generation):
    if not owner_ok or not absent:return "HELD_PROCESS_OR_OWNER"
    if exit_reason=="CRASH_NATIVE" and generation:
        return "ISOLATED_READABILITY_NATIVE_CRASH" if started else "HELD_NATIVE_UNBOUND"
    if am=="AM_EXACT_ONE_PASS":
        if lstatus!="EXACT_ONE_PASS" or not started:return "HELD_AM_LISTENER_CONTRADICTION"
        if rstatus!="READY_NO_EXCEPTION":return "HELD_RUNNER_OBSERVATION"
        if exit_reason=="EXIT_SELF" and generation:return "ISOLATED_READABILITY_EXACT_PASS"
        if generation:return "ISOLATED_READABILITY_BODY_PASS_EXIT_OTHER"
        return "ISOLATED_READABILITY_BODY_PASS_EXIT_HELD"
    if lstatus=="EXACT_ONE_FAILURE" and started and am=="AM_HELD":return "ISOLATED_READABILITY_JUNIT_FAILURE"
    return "HELD_INCOMPLETE"

def observe(a):
    p,digest=check_bind()
    observation={**identity(),"testApkVerified":False,"preProcessAbsentObserved":False,
        "freshProcessObserved":False,"sameOwnedAvdVerified":False,"exitGenerationVerified":False,
        "amCategory":"AM_NOT_RUN","listenerCategory":"HELD","junitFailureCategory":"NONE",
        "runnerCategory":"HELD","runnerFailureCategory":"NONE","exitReason":"HELD_UNCLASSIFIED",
        "rawJunitOneCasePass":False,"result":"HELD_PREFLIGHT"}
    src,run=source_run();root=proof()
    if owner(a):
        adb,serial,_,_,_=a
        def guest(s,timeout=20,maximum=64):return F["fixed_command"]([adb,"-s",serial,"shell",s],timeout=timeout,maximum=maximum)
        def installed():return guest(F["APK_GUEST"].replace("__APK_SHA__",digest),maximum=32)
        if installed()==b"APK_ABSENT\n" and owner(a):
            observation["result"]="HELD_APK_INSTALL"
            try:
                r=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(p)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
                if r.returncode==0 and installed()==b"APK_EXACT\n" and owner(a):
                    check_bind();observation["testApkVerified"]=True
            except (OSError,subprocess.SubprocessError,ValueError):pass
        else:observation["result"]="HELD_APK_NOT_ABSENT"
        if observation["testApkVerified"]:
            nonce=secrets.token_hex(16);env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
            observation["result"]="HELD_MONITOR_START"
            with tempfile.TemporaryDirectory(prefix="hypou-readability-",dir=os.environ["RUNNER_TEMP"]) as name:
                priv=Path(name);procs=[]
                try:
                    for script,file in ((HERE/"listener-monitor.py","listener.json"),(ROOT/"comms-diagnostic/monitor.py","runner.json"),(ROOT/"comms-diagnostic/exit-monitor.py","comms-exit-observations.json")):
                        procs.append(subprocess.Popen([sys.executable,"-I","-B",str(script),adb,serial,str(priv/file)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env))
                    time.sleep(1)
                    if all(q.poll() is None for q in procs) and owner(a):
                        am=guest(TEST_GUEST.replace("__NONCE__",nonce),timeout=130,maximum=64)
                        am_category={b"AM_EXACT_ONE_PASS\n":"AM_EXACT_ONE_PASS",b"AM_HELD\n":"AM_HELD",b"PRE_LIVE_OR_HELD\n":"PRE_LIVE_OR_HELD"}.get(am,"AM_TRANSPORT_HELD")
                        observation["amCategory"]=am_category
                        absent=am_category in ("AM_EXACT_ONE_PASS","AM_HELD")
                        observation["preProcessAbsentObserved"]=absent
                        if absent:
                            deadline=time.monotonic()+8
                            while procs[-1].poll() is None and time.monotonic()<deadline:time.sleep(.2)
                        for q in procs:F["stop"](q)
                        ls,lf,started=listener_receipt(read_private(priv/"listener.json"),nonce,src,run)
                        rs,rf=runner_receipt(read_private(priv/"runner.json"),src,run)
                        ex,gen=exit_receipt(read_private(priv/"comms-exit-observations.json"),src,run)
                        observation.update(listenerCategory=ls,junitFailureCategory=lf,runnerCategory=rs,runnerFailureCategory=rf,
                            exitReason=ex,exitGenerationVerified=gen,freshProcessObserved=absent and started,
                            rawJunitOneCasePass=ls=="EXACT_ONE_PASS")
                        owner_ok=owner(a)
                        if owner_ok:
                            check_bind();require(installed()==b"APK_EXACT\n")
                        observation["sameOwnedAvdVerified"]=owner_ok
                        observation["result"]=classify(am_category,ls,rs,ex,started,absent,owner_ok,gen)
                except (OSError,subprocess.SubprocessError,ValueError,KeyError,TypeError):observation["result"]="HELD_OBSERVATION"
                finally:
                    for q in procs:F["stop"](q)
    write(root/"readability-private-observation.json",observation)
    return 0 if observation["result"]=="ISOLATED_READABILITY_EXACT_PASS" else 2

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
    return T["confirm_empty_after_owned_exit"](a,p,F)

def finish(cleaned,rc):
    require(cleaned in tuple(map(str,CLEANUP)) and rc in ("0","2"))
    p=proof();j=read_private(p/"readability-private-observation.json")
    if not j:j={**identity(),"result":"HELD_NO_OBSERVATION"}
    require(bound_local(j))
    result=j.get("result")
    valid=(result=="ISOLATED_READABILITY_EXACT_PASS" and rc=="0" and cleaned=="0" and
        j.get("testApkVerified") is True and j.get("preProcessAbsentObserved") is True and
        j.get("freshProcessObserved") is True and j.get("sameOwnedAvdVerified") is True and
        j.get("exitGenerationVerified") is True and j.get("rawJunitOneCasePass") is True and
        j.get("listenerCategory")=="EXACT_ONE_PASS" and j.get("runnerCategory")=="READY_NO_EXCEPTION" and
        j.get("amCategory")=="AM_EXACT_ONE_PASS" and j.get("exitReason")=="EXIT_SELF")
    if result=="ISOLATED_READABILITY_EXACT_PASS" and not valid and cleaned=="0":result="HELD_RECEIPT_CONSISTENCY"
    j["observationResult"]=result;j["cleanupCategory"]=CLEANUP[int(cleaned)];j["cleanupVerified"]=cleaned=="0"
    j["result"]=result if cleaned=="0" else "HELD_CLEANUP"
    j["valid"]=bool(valid)
    write(p/"readability-single-observation.json",j)
    print("Readability single diagnostic:",j["result"],"ordinary and full116 unchanged.")
    return 0 if valid else 2

def verify_final():
    j=read_private(proof()/"readability-single-observation.json")
    require(bound_local(j) and type(j.get("cleanupVerified")) is bool and j.get("cleanupCategory") in CLEANUP.values() and
        j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED") and type(j.get("valid")) is bool)
    observed=j.get("observationResult")
    require(observed in ("ISOLATED_READABILITY_EXACT_PASS","ISOLATED_READABILITY_BODY_PASS_EXIT_OTHER",
        "ISOLATED_READABILITY_BODY_PASS_EXIT_HELD","ISOLATED_READABILITY_NATIVE_CRASH","ISOLATED_READABILITY_JUNIT_FAILURE",
        "HELD_PROCESS_OR_OWNER","HELD_NATIVE_UNBOUND","HELD_AM_LISTENER_CONTRADICTION","HELD_RUNNER_OBSERVATION",
        "HELD_INCOMPLETE","HELD_PREFLIGHT","HELD_APK_INSTALL","HELD_APK_NOT_ABSENT","HELD_MONITOR_START",
        "HELD_OBSERVATION","HELD_NO_OBSERVATION","HELD_RECEIPT_CONSISTENCY"))
    require(j.get("result")== (observed if j["cleanupVerified"] else "HELD_CLEANUP"))
    expected=(observed=="ISOLATED_READABILITY_EXACT_PASS" and j["cleanupVerified"] and
        all(j.get(k) is True for k in ("testApkVerified","preProcessAbsentObserved","freshProcessObserved","sameOwnedAvdVerified",
                                       "exitGenerationVerified","rawJunitOneCasePass")) and
        j.get("listenerCategory")=="EXACT_ONE_PASS" and j.get("runnerCategory")=="READY_NO_EXCEPTION" and
        j.get("amCategory")=="AM_EXACT_ONE_PASS" and j.get("exitReason")=="EXIT_SELF")
    require(j["valid"]==expected)
    return 0 if expected else 2

def main(argv):
    source_run()
    if argv==["--bind-apk"]:local_bind();return 0
    if argv==["--verify-final"]:return verify_final()
    if len(argv)==6 and argv[0] in ("--observe","--cleanup"):
        a=args_checked(argv[1:])
        return observe(a) if argv[0]=="--observe" else cleanup(a)
    if len(argv)==3 and argv[0]=="--finish":return finish(*argv[1:])
    return 7 if argv[:1]==["--cleanup"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,KeyError,TypeError,AttributeError,subprocess.SubprocessError):
        print("Readability single diagnostic: fixed gate held.");sys.exit(7 if sys.argv[1:2]==["--cleanup"] else 2)
