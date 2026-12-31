"""Three exact class chunks, separate diagnostic only; no full116 accounting."""
import hashlib,json,os,re,runpy,secrets,signal,subprocess,sys,tempfile,time
from pathlib import Path
ROOT=Path("qa/android")
HERE=ROOT/"comms-chunks"
F=runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_owner")
T=runpy.run_path(str(ROOT/"feature-targeted116.py"),run_name="_cleanup")
L=runpy.run_path(str(HERE/"listener-monitor.py"),run_name="_listener")
PARENT="69bed06bf820bbbb50e72add1256af5921e0d84b"
BRANCH="refs/heads/kmp-native/android-feature-comms-chunks-diagnostic"
CHUNKS=[{"chunk":1,"className":"app.hypou.comms.ChatMessageReadabilityUiTest","sourcePath":"feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/ChatMessageReadabilityUiTest.kt","sourceSHA256":"1292e91a1706721572297efebaa921ecac533511e5be4623579259dc6b46847f","methods":{"onlyCanonicalOwnRowsShowSentOrValidReadAndInvalidClockIsNotInvented":"C101","realConversationUsesExistingOneItemPerMessageAndNoExtraRequestsFromPresentation":"C102","renderedBubblesDistinguishOwnPeerSystemDeletedAndExactReadStatus":"C103"}},{"chunk":2,"className":"app.hypou.comms.ChatTimelineUiTest","sourcePath":"feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/ChatTimelineUiTest.kt","sourceSHA256":"722714206f0bb45c22dd15ad5a6d8b1ba6b11eab63cc2276434c9c3f88b4f957","methods":{"olderPagePreservesPriorBoundaryAndNewConversationStartsAtOwnTail":"C201","opensLatestAndFollowsNewMessageOnlyAtTail":"C202"}},{"chunk":3,"className":"app.hypou.comms.CommsUIProof","sourcePath":"feature-comms/src/androidInstrumentedTest/kotlin/app/hypou/comms/CommsUIProof.kt","sourceSHA256":"6725d9d8e9f81d597ec64d173b21dcd2f6228d126092975ef20fcda2b3a52741","methods":{"archiveAndModerationRequireUserActions":"C301","permissionCancelAndExplicitSendAreSeparate":"C302","signingOutDiscardsStagedAudioWithoutSendingItToEitherAccount":"C303","stalePermissionAfterBackgroundCannotStartCapture":"C304","uncertainAudioVerificationIsReadOnlyAndExplicitRetryReusesOriginalRequest":"C305","uncertainPhotoAndVideoVerificationNeverPostsAgain":"C306"}}]
LISTENER="app.hypou.comms.HypouCommsChunkListener"
PACKAGE=F["PACKAGE"];RUNNER=F["RUNNER"]
SCOPE="optional-android-comms-readability-tail-chunks"
HISTORY="3d5c0e8ba2032e0d853f4fee01ce8aa67987209e684ae551f3f36189226a0b35"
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
    if not ok:raise ValueError("comms chunk gate held")
def replace_one(s,a,b,n=1):
    require(s.count(a)==n)
    return s.replace(a,b)
def test_guest(chunk):
    require(chunk in CHUNKS)
    klass=chunk["className"];methods=chunk["methods"];size=len(methods)
    mapping=";".join('m["'+method+'"]="'+case+'"' for method,case in methods.items())
    return r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
pid=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$pid" = '|1' ] || { printf 'PRE_LIVE_OR_HELD\n'; exit; }
fixed=$(
 (
   toybox timeout -k 1 180 am instrument --user 0 -w -r -e class '__CLASS__' -e hypouOwnedCommsDiagnostic '__NONCE__' -e listener __LISTENER__ -e hypouOwnedCommsChunkDiagnostic '__NONCE__' -e hypouOwnedCommsExitDiagnostic 1 app.hypou.comms.kmp.test/app.hypou.comms.HypouOwnedCommsTestRunner | head -c 65537
   [ "$?" = 0 ] || exit 1
   printf '__END_HYPOU_ISOLATED__\n'
 ) | awk '
   BEGIN{cl="__CLASS__";want=__SIZE__;__MAPPING__}
   function fail(){bad=1}
   function reset(){c=0;t=0;n=0;u=0;id=0;s=0;heading=0;te=""}
   {
     if(sentinel){fail();next}
     if($0=="__END_HYPOU_ISOLATED__"){sentinel=1;next}
     bytes+=length($0)+1;if(bytes>65536 || length($0)>4096 || NR>2048 || $0 ~ /[[:cntrl:]]/){fail();next}
     if(final){fail();next}
     if($0=="INSTRUMENTATION_STATUS: class=" cl && count<want){if(++c!=1)fail();next}
     if(index($0,"INSTRUMENTATION_STATUS: test=")==1 && count<want){
       te=substr($0,length("INSTRUMENTATION_STATUS: test=")+1)
       if(++t!=1 || !(te in m))fail();next
     }
     if($0=="INSTRUMENTATION_STATUS: numtests=" want && count<want){if(++n!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: current=" (count+1) && count<want){if(++u!=1)fail();next}
     if($0=="INSTRUMENTATION_STATUS: id=AndroidJUnitRunner" && count<want){if(++id!=1)fail();next}
     if(($0=="INSTRUMENTATION_STATUS: stream=" || $0=="INSTRUMENTATION_STATUS: stream=.") && count<want){
       if(++s!=1 || (stage==0 && $0!="INSTRUMENTATION_STATUS: stream=") || (stage==1 && $0!="INSTRUMENTATION_STATUS: stream=."))fail();next
     }
     if(stage==0 && count==0 && s==1 && $0==cl ":"){if(++heading!=1)fail();next}
     if($0=="" && !final)next
     if(($0=="INSTRUMENTATION_STATUS_CODE: 1" && stage==0) || ($0=="INSTRUMENTATION_STATUS_CODE: 0" && stage==1)){
       if(c!=1 || t!=1 || n!=1 || u!=1 || id!=1 || s!=1 || !(te in m) || heading!=((stage==0 && count==0)?1:0))fail()
       if(stage==0){if(te in seen)fail();active=te;stage=1}
       else{if(te!=active || te in seen)fail();seen[te]=1;order=order (count?",":"") m[te];count++;stage=0}
       reset();next
     }
     if(count==want && stage==0 && $0=="INSTRUMENTATION_RESULT: stream=" && ++stream==1)next
     if(count==want && stage==0 && stream==1 && $0 ~ /^Time: [0-9]+(\.[0-9]+)?$/ && ++total==1)next
     if(count==want && stage==0 && stream==1 && total==1 && $0=="OK (" want " tests)" && ++ok==1)next
     if(count==want && stage==0 && stream==1 && total==1 && ok==1 && $0=="INSTRUMENTATION_CODE: -1"){final=1;next}
     fail()
   }
   END{if(!bad && sentinel==1 && final==1 && stage==0 && count==want)print "AM_EXACT_CLASS_PASS:" order;else print "AM_HELD"}'
) || fixed=AM_HELD
case "$fixed" in AM_EXACT_CLASS_PASS:C[123]0[1-6]*|AM_HELD) printf '%s\n' "$fixed";; *) printf 'AM_HELD\n';; esac
""".replace("__CLASS__",klass).replace("__SIZE__",str(size)).replace("__MAPPING__",mapping).replace("__LISTENER__",LISTENER)

def source_run():
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch(r"[0-9a-f]{40}",source) and re.fullmatch(r"[1-9][0-9]{0,20}",run) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1")
    require(os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return source,run
def identity():
    s,r=source_run()
    return {"schema":1,"source":s,"runId":r,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,
        "ordinaryGateValidated":False,"full116GateValidated":False,"production":False,"provider":False,
        "staging":False,"physical":False,"selected":11,"priorSelectedComms":34,"priorRecordedPassesNotRepeated":23,"persistentStateExplicitlyCleared":False,"receiptKind":"derived-fixed-listener-not-gradle-xml","priorFull116ReceiptSha256":HISTORY}
def bound_local(j):
    i=identity();return isinstance(j,dict) and all(j.get(k)==v for k,v in i.items())
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-comms-chunks-proof"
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
    j=F["load"](proof()/"chunks-off.json")
    require(j.get("manifestVerified") is True and all(j.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    a=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(a)==j.get("apkSha256"))
    return j,a
def local_bind():
    require(all(sha(Path(c["sourcePath"]))==c["sourceSHA256"] for c in CHUNKS))
    product=Path("feature-comms/src/androidMain/kotlin/app/hypou/comms/ChatMessagePresentation.kt")
    require(sha(product)==PRODUCT_SHA)
    _,a=off_app();p=apk()
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    require(analyzer.is_absolute() and analyzer.is_file())
    raw=T["fixed_capture"]([str(analyzer),"manifest","print",str(p)])
    m=T["manifest_ok"](raw,"feature-comms")
    require(m["minSdk"]==24 and m["targetSdk"]==35 and m["package"]==PACKAGE and m["targetPackage"]==PACKAGE and m["runner"]==RUNNER)
    write(proof()/"chunks-apk.json",{**identity(),"appSha256":sha(a),"testApkSha256":sha(p),
        "offReceiptSha256":sha(proof()/"chunks-off.json"),"testSourcesVerified":True,"presentationSourceSha256":PRODUCT_SHA,"manifest":m})
    print("COMMS_CHUNKS_TEST_APK_TARGET35_VERIFIED")
def check_bind():
    j=F["load"](proof()/"chunks-apk.json");_,a=off_app();p=apk()
    require(bound_local(j) and j.get("appSha256")==sha(a) and j.get("testApkSha256")==sha(p) and
        j.get("offReceiptSha256")==sha(proof()/"chunks-off.json") and
        j.get("testSourcesVerified") is True and all(sha(Path(c["sourcePath"]))==c["sourceSHA256"] for c in CHUNKS) and j.get("presentationSourceSha256")==PRODUCT_SHA)
    require(j.get("manifest")=={"package":PACKAGE,"targetPackage":PACKAGE,"runner":RUNNER,"minSdk":24,"targetSdk":35})
    return p,j["testApkSha256"]
def args_checked(a):return T["owner_args"](*a)
def owner(a):return F["owner"](*a)=="OWNER_EXACT"

def listener_receipt(j,nonce,s,r,chunk):
    expected=L["IDS"][chunk]
    def held():return "HELD",{k:"NOT_OBSERVED" for k in sorted(expected)},[],False
    if not F["bound"](j,s,r,"optional-comms-chunk-junit-listener") or j.get("errors")!=[] or j.get("chunk")!=chunk:return held()
    events=j.get("events",[])
    if type(events) is not list or not events or len(events)>2+3*len(expected):return held()
    o=L["Observer"](nonce.encode("ascii"),chunk)
    for n,e in enumerate(events,1):
        if type(e) is not dict or set(e)!={"sequence","phase","category","caseId"} or type(e["sequence"]) is not int or e["sequence"]!=n:return held()
        try:row=o.prefix+L["TARGET"]+b":"+e["phase"].encode("ascii")+b":"+e["category"].encode("ascii")+b":"+e["caseId"].encode("ascii")
        except (AttributeError,UnicodeError):return held()
        if not o.accept(row):return held()
    if o.target is None:return held()
    order=[e["caseId"] for e in events if e["phase"]=="TEST_STARTED"]
    states={k:o.results.get(k,"NOT_OBSERVED") for k in sorted(expected)}
    if o.active:states[o.active]="STARTED_PARTIAL" if o.fault is None else "PARTIAL_"+o.fault
    return {"TERMINAL_PASS":"EXACT_CLASS_PASS","TERMINAL_FAIL":"EXACT_CLASS_FAILURE"}.get(o.state,"PARTIAL"),states,order,bool(order)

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
ABSENT_GUEST=r"""exec 2>/dev/null
pid=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
if [ "$pid" = '|1' ]; then printf 'ABSENT\n'; else printf 'LIVE_OR_HELD\n'; fi
"""
def classify(j):
    if not all(j.get(k) is True for k in ("preProcessAbsentObserved","freshProcessObserved","postProcessAbsentObserved","sameOwnedAvdVerified","testApkVerified")):return "HELD_PROCESS_OR_OWNER"
    if j["exitReason"]=="CRASH_NATIVE" and j["exitGenerationVerified"]:return "ISOLATED_CLASS_NATIVE_CRASH"
    if j["amCategory"]=="AM_EXACT_CLASS_PASS":
        if j["listenerCategory"]!="EXACT_CLASS_PASS" or j["amOrder"]!=j["startedOrder"]:return "HELD_AM_LISTENER_CONTRADICTION"
        if j["runnerCategory"]!="READY_NO_EXCEPTION":return "HELD_RUNNER_OBSERVATION"
        if not j["exitGenerationVerified"]:return "ISOLATED_CLASS_BODY_PASS_EXIT_HELD"
        return "ISOLATED_CLASS_EXACT_PASS" if j["exitReason"]=="EXIT_SELF" else "ISOLATED_CLASS_BODY_PASS_EXIT_OTHER"
    if j["listenerCategory"]=="EXACT_CLASS_FAILURE" and j["amCategory"]=="AM_HELD":return "ISOLATED_CLASS_JUNIT_FAILURE"
    return "HELD_INCOMPLETE"

def blank(chunk):
    return {"chunk":chunk["chunk"],"className":chunk["className"],"expected":len(chunk["methods"]),
        "testApkVerified":False,"preProcessAbsentObserved":False,"freshProcessObserved":False,
        "postProcessAbsentObserved":False,"sameOwnedAvdVerified":False,"exitGenerationVerified":False,
        "amCategory":"AM_NOT_RUN","listenerCategory":"HELD","runnerCategory":"HELD","runnerFailureCategory":"NONE",
        "exitReason":"HELD_UNCLASSIFIED","rawJunitClassPass":False,"cases":{k:"NOT_OBSERVED" for k in sorted(chunk["methods"].values())},
        "startedOrder":[],"amOrder":[],"result":"NOT_RUN_PRIOR_HELD"}
def am_receipt(raw,chunk):
    expected=set(chunk["methods"].values())
    if raw==b"AM_HELD\n":return "AM_HELD",[]
    if raw==b"PRE_LIVE_OR_HELD\n":return "PRE_LIVE_OR_HELD",[]
    if re.fullmatch(rb"AM_EXACT_CLASS_PASS:C[123]0[1-6](?:,C[123]0[1-6]){1,5}\n",raw):
        order=raw[:-1].split(b":",1)[1].decode("ascii").split(",")
        if len(order)==len(expected) and set(order)==expected:return "AM_EXACT_CLASS_PASS",order
    return "AM_TRANSPORT_HELD",[]
def run_class(a,digest,chunk,guest,installed,nonces):
    j=blank(chunk);j["result"]="HELD_PREFLIGHT"
    src,run=source_run();adb,serial,_,_,_=a
    if not owner(a) or installed()!=b"APK_EXACT\n" or guest(ABSENT_GUEST)!=b"ABSENT\n":return j
    check_bind();j["testApkVerified"]=True
    nonce=secrets.token_hex(16);require(nonce not in nonces);nonces.add(nonce)
    env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
    j["result"]="HELD_MONITOR_START"
    with tempfile.TemporaryDirectory(prefix="hypou-chunks-",dir=os.environ["RUNNER_TEMP"]) as name:
        priv=Path(name);procs=[]
        try:
            for script,file,extra in ((HERE/"listener-monitor.py","listener.json",[str(chunk["chunk"])]),
                (ROOT/"comms-diagnostic/monitor.py","runner.json",[]),
                (ROOT/"comms-diagnostic/exit-monitor.py","comms-exit-observations.json",[])):
                procs.append(subprocess.Popen([sys.executable,"-I","-B",str(script),adb,serial,str(priv/file),*extra],
                    stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env))
            time.sleep(1)
            if all(q.poll() is None for q in procs) and owner(a) and installed()==b"APK_EXACT\n":
                am=guest(test_guest(chunk).replace("__NONCE__",nonce),timeout=190,maximum=64)
                j["amCategory"],j["amOrder"]=am_receipt(am,chunk)
                j["preProcessAbsentObserved"]=j["amCategory"] in ("AM_EXACT_CLASS_PASS","AM_HELD")
                if j["preProcessAbsentObserved"]:
                    deadline=time.monotonic()+8
                    while procs[-1].poll() is None and time.monotonic()<deadline:time.sleep(.2)
                for q in procs:F["stop"](q)
                ls,states,order,started=listener_receipt(read_private(priv/"listener.json"),nonce,src,run,chunk["chunk"])
                rs,rf=runner_receipt(read_private(priv/"runner.json"),src,run)
                ex,gen=exit_receipt(read_private(priv/"comms-exit-observations.json"),src,run)
                j.update(listenerCategory=ls,cases=states,startedOrder=order,runnerCategory=rs,runnerFailureCategory=rf,
                    exitReason=ex,exitGenerationVerified=gen,freshProcessObserved=j["preProcessAbsentObserved"] and started,
                    rawJunitClassPass=ls=="EXACT_CLASS_PASS")
                if owner(a) and installed()==b"APK_EXACT\n":
                    check_bind()
                    j["postProcessAbsentObserved"]=guest(ABSENT_GUEST)==b"ABSENT\n"
                    j["sameOwnedAvdVerified"]=owner(a) and installed()==b"APK_EXACT\n"
                j["result"]=classify(j)
        except (OSError,subprocess.SubprocessError,ValueError,KeyError,TypeError):j["result"]="HELD_OBSERVATION"
        finally:
            for q in procs:F["stop"](q)
    return j
def observe(a):
    p,digest=check_bind()
    j={**identity(),"testApkVerified":False,"chunks":[blank(c) for c in CHUNKS],"result":"HELD_PREFLIGHT"}
    if owner(a):
        adb,serial,_,_,_=a
        def guest(s,timeout=20,maximum=64):return F["fixed_command"]([adb,"-s",serial,"shell",s],timeout=timeout,maximum=maximum)
        def installed():return guest(F["APK_GUEST"].replace("__APK_SHA__",digest),maximum=32)
        if installed()==b"APK_ABSENT\n" and guest(ABSENT_GUEST)==b"ABSENT\n" and owner(a):
            j["result"]="HELD_APK_INSTALL"
            try:
                r=subprocess.run([adb,"-s",serial,"install","-t","--user","0",str(p)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=45)
                if r.returncode==0 and installed()==b"APK_EXACT\n" and owner(a):
                    check_bind();j["testApkVerified"]=True
            except (OSError,subprocess.SubprocessError,ValueError):pass
        else:j["result"]="HELD_APK_NOT_ABSENT"
        if j["testApkVerified"]:
            nonces=set()
            for i,chunk in enumerate(CHUNKS):
                c=run_class(a,digest,chunk,guest,installed,nonces);j["chunks"][i]=c
                # Never rerun a class. Continue only with positive ownership,
                # local installed APK and process absence after preceding class.
                if not (c["sameOwnedAvdVerified"] and c["postProcessAbsentObserved"]):break
            j["result"]="ISOLATED_TAIL_EXACT_PASS" if all(c["result"]=="ISOLATED_CLASS_EXACT_PASS" for c in j["chunks"]) else "ISOLATED_TAIL_HELD"
    write(proof()/"chunks-private-observation.json",j)
    return 0 if j["result"]=="ISOLATED_TAIL_EXACT_PASS" else 2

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

def check_chunks(j):
    require(bound_local(j) and type(j.get("testApkVerified")) is bool)
    rows=j.get("chunks")
    require(type(rows) is list and len(rows)==3)
    observed=[]
    for c,w in zip(rows,CHUNKS):
        require(type(c) is dict and c.get("chunk")==w["chunk"] and c.get("className")==w["className"] and c.get("expected")==len(w["methods"]))
        require(set(c)==set(blank(w)))
        require(all(type(c[k]) is bool for k in ("testApkVerified","preProcessAbsentObserved","freshProcessObserved","postProcessAbsentObserved","sameOwnedAvdVerified","exitGenerationVerified","rawJunitClassPass")))
        require(type(c["cases"]) is dict and set(c["cases"])==set(w["methods"].values()))
        allowed={"PASSED","NOT_OBSERVED","STARTED_PARTIAL","IGNORED","ASSUMPTION","PARTIAL_ASSUMPTION"}|{x.decode("ascii") for x in L["FAILURES"]}|{"PARTIAL_"+x.decode("ascii") for x in L["FAILURES"]}
        require(all(x in allowed for x in c["cases"].values()))
        order=c["startedOrder"];require(type(order) is list and len(order)==len(set(order)) and set(order)<=set(c["cases"]))
        require(c["amCategory"] in ("AM_NOT_RUN","AM_EXACT_CLASS_PASS","AM_HELD","PRE_LIVE_OR_HELD","AM_TRANSPORT_HELD"))
        am=c["amOrder"];require(type(am) is list)
        require((len(am)==len(c["cases"]) and set(am)==set(c["cases"])) if c["amCategory"]=="AM_EXACT_CLASS_PASS" else am==[])
        require(c["listenerCategory"] in ("HELD","PARTIAL","EXACT_CLASS_PASS","EXACT_CLASS_FAILURE"))
        require(c["runnerCategory"] in ("HELD","READY_NO_EXCEPTION","EXCEPTION") and c["runnerFailureCategory"] in RUNNER_FAILURES|{"NONE"})
        require(c["exitReason"] in DEFINITE|HELD_EXIT|{"HELD_UNCLASSIFIED"} and c["exitGenerationVerified"]==(c["exitReason"] in DEFINITE))
        require(c["rawJunitClassPass"]==(c["listenerCategory"]=="EXACT_CLASS_PASS"))
        if c["rawJunitClassPass"]:require(set(c["cases"].values())=={"PASSED"} and set(order)==set(c["cases"]))
        held=("NOT_RUN_PRIOR_HELD","HELD_PREFLIGHT","HELD_MONITOR_START","HELD_OBSERVATION")
        require(c["result"] in held or c["result"]==classify(c))
        if observed and not (observed[-1]["sameOwnedAvdVerified"] and observed[-1]["postProcessAbsentObserved"]):require(c==blank(w))
        observed.append(c)
    return all(c["result"]=="ISOLATED_CLASS_EXACT_PASS" for c in rows)
def finish(cleaned,rc):
    require(cleaned in tuple(map(str,CLEANUP)) and rc in ("0","2"))
    p=proof();j=read_private(p/"chunks-private-observation.json")
    if not j:j={**identity(),"testApkVerified":False,"chunks":[blank(c) for c in CHUNKS],"result":"HELD_NO_OBSERVATION"}
    all_pass=check_chunks(j)
    result=j.get("result")
    require(result in ("ISOLATED_TAIL_EXACT_PASS","ISOLATED_TAIL_HELD","HELD_PREFLIGHT","HELD_APK_INSTALL","HELD_APK_NOT_ABSENT","HELD_NO_OBSERVATION"))
    valid=all_pass and j["testApkVerified"] and result=="ISOLATED_TAIL_EXACT_PASS" and rc=="0" and cleaned=="0"
    if result=="ISOLATED_TAIL_EXACT_PASS" and not valid and cleaned=="0":result="HELD_RECEIPT_CONSISTENCY"
    j["observationResult"]=result;j["cleanupCategory"]=CLEANUP[int(cleaned)];j["cleanupVerified"]=cleaned=="0"
    j["result"]=result if cleaned=="0" else "HELD_CLEANUP";j["valid"]=bool(valid)
    write(p/"chunks-observation.json",j)
    print("Comms tail diagnostic:",j["result"],"ordinary and full116 unchanged.")
    return 0 if valid else 2
def verify_final():
    j=read_private(proof()/"chunks-observation.json")
    all_pass=check_chunks(j)
    require(type(j.get("cleanupVerified")) is bool and j.get("cleanupCategory") in CLEANUP.values() and
        j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED") and type(j.get("valid")) is bool)
    observed=j.get("observationResult")
    require(observed in ("ISOLATED_TAIL_EXACT_PASS","ISOLATED_TAIL_HELD","HELD_PREFLIGHT","HELD_APK_INSTALL","HELD_APK_NOT_ABSENT","HELD_NO_OBSERVATION","HELD_RECEIPT_CONSISTENCY"))
    require(j["result"]==(observed if j["cleanupVerified"] else "HELD_CLEANUP"))
    expected=all_pass and j["testApkVerified"] and j["cleanupVerified"] and observed=="ISOLATED_TAIL_EXACT_PASS"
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
        print("Comms tail diagnostic: fixed gate held.");sys.exit(7 if sys.argv[1:2]==["--cleanup"] else 2)
