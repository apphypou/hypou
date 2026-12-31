"""Standalone synthetic diagnostic; never an ordinary test or production gate."""
import hashlib, json, os, re, runpy, secrets, signal, subprocess, sys, tempfile, time
from pathlib import Path
from xml.etree import ElementTree as ET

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
def manifest35_ok(raw):
    try:
        if not F["manifest_ok"](raw):return False
        m=ET.fromstring(raw);sdk=m.findall("uses-sdk")
        return len(sdk)==1 and sdk[0].get("{http://schemas.android.com/apk/res/android}targetSdkVersion")=="35"
    except (ET.ParseError,TypeError,ValueError):return False
def local_apk():
    paths=list(Path("feature-comms/build/outputs/apk/androidTest/debug").glob("*.apk"))
    if len(paths)!=1 or paths[0].is_symlink() or not paths[0].is_file():raise ValueError("apk")
    apk=paths[0]
    p=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer"
    if not manifest35_ok(F["fixed_command"]([str(p),"manifest","print",str(apk)])):raise ValueError("manifest")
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
AM_REJECTIONS=frozenset("""AFTER_SENTINEL OUTPUT_BOUND AFTER_FINAL STATUS_DUPLICATE STATUS_FIELDS
UNEXPECTED_RECORD UNEXPECTED_CRASH_CANCELED UNEXPECTED_CRASH_TEXT_ONLY UNEXPECTED_CANCELED_ONLY
UNEXPECTED_FAILURE_STATUS UNEXPECTED_ERROR_STATUS UNEXPECTED_STACK_FIELD UNEXPECTED_CRASH_AND_STATUS
UNEXPECTED_FAILURE_STACK_ASSERTION UNEXPECTED_FAILURE_STACK_COMPARISON UNEXPECTED_FAILURE_STACK_ILLEGAL_STATE
UNEXPECTED_FAILURE_STACK_COMPOSE_TIMEOUT UNEXPECTED_FAILURE_STACK_COMPOSE_NOT_IDLE UNEXPECTED_FAILURE_STACK_APP_NOT_IDLE
NO_END FINAL_MISSING PIPE FIXED_OUTPUT""".split())
def typed_am_script(s):
    # Both standalone invocations: identical pass grammar and bounds.
    # An exact bound JUnit failure may use a fixed first-stack-class category,
    # never stack text; all previously rejected inputs remain rejected.
    replacements=(
        ('function fail(){bad=1}', '''function fail(kind){if(!bad)detail=kind;bad=1;if(kind!="UNEXPECTED_RECORD" && kind!="OUTPUT_BOUND")classUnsafe=1}
   function stack_is(line,name, prefix){prefix="INSTRUMENTATION_STATUS: stack=" name;return line==prefix || index(line,prefix ": ")==1}
   function stack_class(line){
     if(stack_is(line,"java.lang.AssertionError"))return "ASSERTION"
     if(stack_is(line,"org.junit.ComparisonFailure"))return "COMPARISON"
     if(stack_is(line,"java.lang.IllegalStateException"))return "ILLEGAL_STATE"
     if(stack_is(line,"androidx.compose.ui.test.ComposeTimeoutException"))return "COMPOSE_TIMEOUT"
     if(stack_is(line,"androidx.compose.ui.test.junit4.android.ComposeNotIdleException"))return "COMPOSE_NOT_IDLE"
     if(stack_is(line,"androidx.test.espresso.AppNotIdleException"))return "APP_NOT_IDLE"
     return ""
   }''',1),
        ('if(sentinel){fail();next}','if(sentinel){fail("AFTER_SENTINEL");next}',1),
        ('|| $0 ~ /[[:cntrl:]]/){fail();next}',
         '|| $0 ~ /[[:cntrl:]]/){if(bytes>65536 || length($0)>4096 || NR>2048 || stage!=1 || stackTotal!=1 || substr($0,1,1)!="\\t")classUnsafe=1;fail("OUTPUT_BOUND");next}',1),
        ('if(final){fail();next}','if(final){fail("AFTER_FINAL");next}',1),
        ('!=1)fail();next}', '!=1)fail("STATUS_DUPLICATE");next}',6),
        ('if(c!=1 || t!=1 || n!=1 || u!=1 || id!=1 || s!=1)fail()','if(c!=1 || t!=1 || n!=1 || u!=1 || id!=1 || s!=1)fail("STATUS_FIELDS")',1),
        ('     fail()\n','''     if($0=="INSTRUMENTATION_RESULT: shortMsg=Process crashed.")crashText++
     if($0=="INSTRUMENTATION_CODE: 0")cancelCode++
     if(stage==1 && c==1 && t==1 && n==1 && u==1 && id==1 && $0=="INSTRUMENTATION_STATUS_CODE: -2"){
         failureCode++
         if(s==1 && stackTotal==1 && stackField==1 && savedStackClass!="")boundStackFailure++
         else classUnsafe=1
     }else if(index($0,"INSTRUMENTATION_STATUS_CODE:")==1)classUnsafe=1
     if(stage==1 && c==1 && t==1 && n==1 && u==1 && id==1 && $0=="INSTRUMENTATION_STATUS_CODE: -1")errorCode++
     if(index($0,"INSTRUMENTATION_STATUS: stack=")==1){
         stackTotal++
         if(stage==1)stackField++
         if(stage==1 && stackTotal==1)savedStackClass=stack_class($0)
         else classUnsafe=1
     }else if(index($0,"INSTRUMENTATION_STATUS:")==1)classUnsafe=1
     fail("UNEXPECTED_RECORD")
''',1),
        ('END{if(!bad && sentinel==1 && final==1 && stage==2)print "AM_EXACT_ONE_PASS";else print "AM_HELD"}',
         '''END{
      if(!bad && sentinel==1 && final==1 && stage==2)print "AM_EXACT_ONE_PASS"
      else if(bad){
          if(detail=="UNEXPECTED_RECORD"){
              if(crashText==1 && cancelCode==1 && (failureCode==1 || errorCode==1))detail="UNEXPECTED_CRASH_AND_STATUS"
              else if(crashText==1 && cancelCode==1)detail="UNEXPECTED_CRASH_CANCELED"
              else if(crashText==1 && cancelCode==0)detail="UNEXPECTED_CRASH_TEXT_ONLY"
              else if(crashText==0 && cancelCode==1)detail="UNEXPECTED_CANCELED_ONLY"
              else if(failureCode==1 && !errorCode){
                  if(!classUnsafe && sentinel==1 && stackTotal==1 && stackField==1 && boundStackFailure==1 && !crashText && !cancelCode && savedStackClass!="")detail="UNEXPECTED_FAILURE_STACK_" savedStackClass
                  else detail="UNEXPECTED_FAILURE_STATUS"
              }
              else if(errorCode==1 && !failureCode)detail="UNEXPECTED_ERROR_STATUS"
              else if(stackField==1)detail="UNEXPECTED_STACK_FIELD"
          }
          print "AM_HELD_" detail
      }else if(!sentinel)print "AM_HELD_NO_END";else print "AM_HELD_FINAL_MISSING"
   }''',1),
        (') || fixed=AM_HELD\n',') || fixed=AM_HELD_PIPE\n',1),
        ('case "$fixed" in AM_EXACT_ONE_PASS|AM_HELD) printf \'%s\\n\' "$fixed";; *) printf \'AM_HELD\\n\';; esac',
         'case "$fixed" in AM_EXACT_ONE_PASS|'+'|'.join("AM_HELD_"+x for x in sorted(AM_REJECTIONS))+') printf \'%s\\n\' "$fixed";; *) printf \'AM_HELD_FIXED_OUTPUT\\n\';; esac',1),
    )
    for a,b,n in replacements:
        if s.count(a)!=n:raise ValueError("typed AM detail anchor")
        s=s.replace(a,b)
    return s
def normalize_am(mode,raw):
    if mode not in ("LEGACY","TYPED"):return b"","TRANSPORT_HELD"
    if raw==b"AM_EXACT_ONE_PASS\n":return raw,"NONE"
    if mode=="LEGACY" and raw==b"AM_HELD\n":return raw,"NOT_CLASSIFIED"
    for detail in AM_REJECTIONS:
        if raw==("AM_HELD_"+detail+"\n").encode("ascii"):return b"AM_HELD\n",detail
    return b"","TRANSPORT_HELD"
EXIT_REJECTIONS=frozenset("""HELD_UNKNOWN HELD_HEADER HELD_PACKAGE HELD_RECORD HELD_TIMESTAMP HELD_PROCESS
HELD_MATCH_REASON HELD_MULTIPLE HELD_CLOCK HELD_UNKNOWN_OUTPUT HELD_NO_MATCH HELD_READY NO_READY
HELD_PID_INITIAL_ABSENT HELD_PID_INITIAL_AMBIGUOUS HELD_PID_POLL_AMBIGUOUS HELD_PID_CHANGED HELD_START
HELD_START_CHANGED HELD_TIME HELD_TIMEOUT HELD_DUMP HELD_OVERSIZE HELD_RECHECK HELD_UNAVAILABLE
HELD_WATCH_STOPPED HELD_GUEST_OUTPUT""".split())
PID_REJECTIONS=frozenset("CAP MULTI_CANONICAL MULTI_EMITTER_PRESENT MULTI_EMITTER_ABSENT MULTI_EMITTER_AMBIGUOUS STATUS_MISMATCH EMPTY_STATUS MISSING_LF SCALAR_FORMAT LINE_SHAPE".split())
PID_PREFIXES=("HELD_PID_INITIAL_AMBIGUOUS","HELD_PID_POLL_AMBIGUOUS")
def pid_rejection(j,source,run):
    if not F["bound"](j,source,run,"optional-ordinary-comms-guest-exit-reason"):return "NONE","NONE"
    reason=j.get("reason")
    for prefix in PID_PREFIXES:
        for detail in PID_REJECTIONS:
            if reason==prefix+"_"+detail:return prefix,detail
    return "NONE","NONE"
def exit_rejection(j,source,run):
    if not F["bound"](j,source,run,"optional-ordinary-comms-guest-exit-reason"):return "EXIT_RECEIPT_HELD"
    if F["exit_category"](j,source,run)!="HELD":return "NONE"
    reason=j.get("reason")
    canonical,detail=pid_rejection(j,source,run)
    if detail!="NONE":return canonical
    return reason if type(reason) is str and reason in EXIT_REJECTIONS else "EXIT_RECEIPT_HELD"
PROBE_CHAIN=("INBOX_LATE_DENY_CALLER_ENTRY","INBOX_LATE_DENY_REDUCER_ENTRY","INBOX_LATE_DENY_REDUCER_RETIRED","INBOX_LATE_DENY_UI_ENTRY","INBOX_LATE_DENY_UI_CLEARED","INBOX_LATE_DENY_ATTACHMENT_RETIRED","INBOX_LATE_DENY_GUARD_INVALIDATED","INBOX_LATE_DENY_EPOCH_ADVANCED","INBOX_LATE_DENY_SYNC_ENTRY","INBOX_LATE_DENY_SYNC_RETURN","INBOX_LATE_DENY_NOTICE_SET","INBOX_LATE_DENY_RETURN")
TYPED_PROBE_PHASES=F["TYPED_PHASES"] | frozenset(PROBE_CHAIN)
TYPED_PROBE_COUNT=33
PHASE_MILESTONES={"secondReadDenialObserved":"INBOX_LATE_SECOND_READ_DENIAL","typedDenialReturnedObserved":"INBOX_LATE_TYPED_DENIAL_RETURNED",
    "cancelEnterObserved":"INBOX_LATE_FIRST_SUB_CANCEL_ENTER","cancelExitObserved":"INBOX_LATE_FIRST_SUB_CANCEL_EXIT",
    "denialVisibleObserved":"INBOX_LATE_DENIAL_VISIBLE","subscriptionRetiredObserved":"INBOX_LATE_SUB_RETIRED",
    "denyCallerEntryObserved":"INBOX_LATE_DENY_CALLER_ENTRY",
    "denyReducerEntryObserved":"INBOX_LATE_DENY_REDUCER_ENTRY",
    "denyReducerRetiredObserved":"INBOX_LATE_DENY_REDUCER_RETIRED",
    "denyUiEntryObserved":"INBOX_LATE_DENY_UI_ENTRY",
    "denyUiClearedObserved":"INBOX_LATE_DENY_UI_CLEARED",
    "denyAttachmentRetiredObserved":"INBOX_LATE_DENY_ATTACHMENT_RETIRED",
    "denyGuardInvalidatedObserved":"INBOX_LATE_DENY_GUARD_INVALIDATED",
    "denyEpochAdvancedObserved":"INBOX_LATE_DENY_EPOCH_ADVANCED",
    "denySyncEntryObserved":"INBOX_LATE_DENY_SYNC_ENTRY",
    "denySyncReturnObserved":"INBOX_LATE_DENY_SYNC_RETURN",
    "denyNoticeSetObserved":"INBOX_LATE_DENY_NOTICE_SET",
    "denyReturnObserved":"INBOX_LATE_DENY_RETURN"}
def phase_presence(ph):
    count,_,rejection=typed_phase_summary(ph)
    return {k:count>0 and v in ph for k,v in PHASE_MILESTONES.items()}
def typed_phase_summary(ph):
    if not ph or ph[:2]!=F["PHASE_PREFIX"][:2] or any(x not in TYPED_PROBE_PHASES for x in ph) or len(ph)>TYPED_PROBE_COUNT or len(set(ph))!=len(ph):
        return 0,"NONE","PHASE_RECEIPT_UNBOUND"
    # Only the accepted pre-mount marker prefix is observed; not a failure-site claim.
    if ph==F["PHASE_PREFIX"][:2]:return len(ph),ph[-1],"PHASE_PRE_MOUNT"
    if len(ph)!=TYPED_PROBE_COUNT:return len(ph),ph[-1],"PHASE_COUNT"
    if set(ph)!=TYPED_PROBE_PHASES:return len(ph),ph[-1],"PHASE_SET"
    index={v:i for i,v in enumerate(ph)}
    def ordered(*v):return all(index[a]<index[b] for a,b in zip(v,v[1:]))
    if not ordered(*F["TYPED_CHAIN"]):return len(ph),ph[-1],"PHASE_CHAIN_ORDER"
    if not ordered("INBOX_LATE_OBSOLETE_CALL_ENTER",F["TYPED_RETURN"],"INBOX_LATE_DENIAL_VISIBLE"):return len(ph),ph[-1],"PHASE_CALLBACK_ORDER"
    if not ordered("INBOX_LATE_TYPED_DENIAL_RETURNED",*F["TYPED_CANCEL"],"INBOX_LATE_SUB_RETIRED"):return len(ph),ph[-1],"PHASE_CANCEL_ORDER"
    if not ordered("INBOX_LATE_TYPED_DENIAL_RETURNED",*PROBE_CHAIN,"INBOX_LATE_DENIAL_VISIBLE"):return len(ph),ph[-1],"PHASE_DENY_PROBE_ORDER"
    if not ordered("INBOX_LATE_DENY_EPOCH_ADVANCED","INBOX_LATE_FIRST_SUB_CANCEL_ENTER"):return len(ph),ph[-1],"PHASE_PROBE_CANCEL_ORDER"
    return len(ph),ph[-1],"NONE"
LEGACY_PHASES=(F["TYPED_PHASES"]-{"INBOX_LATE_TYPED_DENIAL_RETURNED"})|{"INBOX_LATE_DENIAL_CONSTRUCTED","INBOX_LATE_DENIAL_CAUGHT"}
def legacy_phase_summary(ph):
    if not ph or ph[:2]!=F["PHASE_PREFIX"][:2] or any(x not in LEGACY_PHASES for x in ph) or len(ph)>len(LEGACY_PHASES) or len(set(ph))!=len(ph):return 0,"NONE","PHASE_RECEIPT_UNBOUND"
    # Only the accepted pre-mount marker prefix is observed; not a failure-site claim.
    if ph==F["PHASE_PREFIX"][:2]:return len(ph),ph[-1],"PHASE_PRE_MOUNT"
    return len(ph),ph[-1],"PHASE_LEGACY_OBSERVED"
def observed_exit_reason(j,source,run):
    if not F["bound"](j,source,run,"optional-ordinary-comms-guest-exit-reason"):return "NONE"
    r=j.get("reason")
    return r if type(r) is str and r in (F["OTHER_EXIT"] | {"EXIT_SELF","CRASH_NATIVE"}) else "NONE"
def stock_teardown(j,source,run):
    if type(j) is not dict:return "HELD"
    if j!={"schema":1,"scope":"optional-standalone-comms-stock-termination","diagnosticOnly":True,"ordinaryGateValidated":False,
           "source":source,"runId":run,"runAttempt":"1","exitReason":"USER_REQUESTED","stockCategory":"FINISHED_INSTRUMENTATION"} or type(j.get("schema")) is not int or j.get("diagnosticOnly") is not True or j.get("ordinaryGateValidated") is not False:
        return "HELD"
    return "FINISHED_INSTRUMENTATION"
def test_script(mode,nonce):
    if mode not in ("LEGACY","TYPED") or not re.fullmatch(r"[0-9a-f]{32}",nonce):raise ValueError("mode")
    s=F["TEST_GUEST"]; anchor=" -e hypouOwnedCommsTypedDiagnostic '__NONCE__'"
    if s.count(anchor)!=1:raise ValueError("anchor")
    if mode=="LEGACY":s=s.replace(anchor,"")
    listener_anchor=" -e hypouOwnedCommsExitDiagnostic 1"
    if s.count(listener_anchor)!=1:raise ValueError("listener anchor")
    s=s.replace(listener_anchor," -e hypouOwnedCommsPreMountDiagnostic '__NONCE__' -e listener app.hypou.comms.HypouOwnedCommsPreMountListener"+listener_anchor)
    s=typed_am_script(s)
    return s.replace("__NONCE__",nonce)
AM={b"AM_EXACT_ONE_PASS\n":"EXACT_ONE_PASS",b"AM_HELD\n":"HELD"}
PRE_MOUNT_FAILURES=frozenset("""ASSERTION COMPARISON COMPOSE_TIMEOUT COMPOSE_NOT_IDLE APP_NOT_IDLE ILLEGAL_STATE
ILLEGAL_ARGUMENT NULL_POINTER SECURITY LINKAGE_OTHER NO_CLASS_DEF NO_SUCH_METHOD NO_SUCH_FIELD VERIFY_ERROR ILLEGAL_ACCESS_ERROR
ABSTRACT_METHOD_ERROR INCOMPATIBLE_CLASS_CHANGE INITIALIZER_ERROR BOOTSTRAP_METHOD_ERROR CLASS_CIRCULARITY CLASS_FORMAT_ERROR
UNSUPPORTED_CLASS_VERSION UNSATISFIED_LINK CANCELLATION_FAMILY OUT_OF_MEMORY
RUNTIME_FAMILY ERROR_FAMILY CHAT_READ_DENIED OTHER MULTIPLE""".split())
PRE_MOUNT_COMMON=frozenset("START_ONLY ALLOCATED BASELINE_READY SERVICE_READY".split())
PRE_MOUNT_LEGACY=PRE_MOUNT_COMMON|{"LEGACY_MOUNT_ENTER","LEGACY_BODY_ENTER"}
PRE_MOUNT_TYPED=PRE_MOUNT_COMMON|{"TYPED_READY","TYPED_MOUNT_ENTER","TYPED_BODY_ENTER"}
BOUND_FAILURE_AM=frozenset({"UNEXPECTED_FAILURE_STATUS"} | {x for x in AM_REJECTIONS if x.startswith("UNEXPECTED_FAILURE_STACK_")})
def listener_pre_mount(j,source,run,am,detail,mode):
    # F.phases intentionally rejects non-NONE markers. Only this separate,
    # exact early-held diagnostic may project the original READY/START prefix.
    try:
        events=j.get("events")
        if type(events) is not list or not any(type(e) is dict and e.get("phase")=="PRE_MOUNT_FAILURE" for e in events):return "NONE","NONE",[]
        if not F["bound"](j,source,run,"optional-ordinary-comms-crash-diagnostic") or j.get("errors")!=[] or len(events)!=3:return "HELD_LISTENER_UNBOUND","NONE",[]
        previous=-1
        for i,e in enumerate(events,1):
            if type(e) is not dict or set(e)!={"sequence","phase","category","monotonicNs"} or type(e.get("sequence")) is not int or e["sequence"]!=i:return "HELD_LISTENER_UNBOUND","NONE",[]
            tick=e["monotonicNs"]
            if type(tick) is not int or tick<=0 or tick<previous:return "HELD_LISTENER_UNBOUND","NONE",[]
            previous=tick
        if [(e["phase"],e["category"]) for e in events[:2]]!=[(v,"NONE") for v in F["PHASE_PREFIX"][:2]]:return "HELD_LISTENER_UNBOUND","NONE",[]

        envelope=events[2]["category"]
        if events[2]["phase"]!="PRE_MOUNT_FAILURE" or type(envelope) is not str or envelope.count("__")!=1:return "HELD_LISTENER_UNBOUND","NONE",[]
        kind,stage=envelope.split("__")
        allowed=PRE_MOUNT_LEGACY if mode=="LEGACY" else PRE_MOUNT_TYPED if mode=="TYPED" else ()
        if kind not in PRE_MOUNT_FAILURES or stage not in allowed:return "HELD_LISTENER_UNBOUND","NONE",[]
        projected=dict(j,events=events[:2])
        prefix=F["phases"](projected,source,run)
        if prefix!=F["PHASE_PREFIX"][:2]:return "HELD_LISTENER_UNBOUND","NONE",[]
        if am!=b"AM_HELD\n" or detail not in BOUND_FAILURE_AM:return "HELD_LISTENER_AM_UNBOUND","NONE",[]
        if detail.startswith("UNEXPECTED_FAILURE_STACK_") and kind!="MULTIPLE" and detail.removeprefix("UNEXPECTED_FAILURE_STACK_")!=kind:return "HELD_LISTENER_AM_UNBOUND","NONE",[]
        return kind,stage,prefix
    except (KeyError,TypeError,ValueError,AttributeError):return "HELD_LISTENER_UNBOUND","NONE",[]
POST_SITE_PHASE={
    "DENIAL_WAIT":("INBOX_LATE_OBSOLETE_CALL_RETURNED","INBOX_LATE_DENIAL_VISIBLE"),
    "DENIAL_MAIN_THREAD":("INBOX_LATE_OBSOLETE_CALL_RETURNED","INBOX_LATE_DENIAL_VISIBLE"),
    "RETIRE_WAIT":("INBOX_LATE_DENIAL_VISIBLE","INBOX_LATE_SUB_RETIRED"),
    "RECEIPT_RELEASE":("INBOX_LATE_SUB_RETIRED","INBOX_LATE_RECEIPT_RELEASED"),
    "RECEIPT_WAIT":("INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED"),
    "RECEIPT_IDLE":("INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED"),
    "RECEIPT_DENIAL_VISIBLE":("INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED"),
    "RECEIPT_OLD_ABSENT":("INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED"),
    "RETRY_CLICK":("INBOX_LATE_MANUAL_RETRY","INBOX_LATE_REOPENED"),
    "RETRY_VISIBLE":("INBOX_LATE_MANUAL_RETRY","INBOX_LATE_REOPENED"),
    "RETRY_SUBSCRIPTION":("INBOX_LATE_MANUAL_RETRY","INBOX_LATE_REOPENED"),
    "OBSOLETE_IGNORED":("INBOX_LATE_REOPENED","INBOX_LATE_OBSOLETE_IGNORED"),
    "CURRENT_SIGNAL":("INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE"),
    "FINAL_IDLE":("INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE"),
    "FINAL_VISIBLE":("INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE"),
    "FINAL_DENIAL_ABSENT":("INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE"),
    "FINAL_COUNTS":("INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE")
}
POST_TEST_CHAIN=tuple(F["PHASE_PREFIX"][:7])+("INBOX_LATE_OBSOLETE_CALL_RETURNED","INBOX_LATE_DENIAL_VISIBLE",
    "INBOX_LATE_SUB_RETIRED","INBOX_LATE_RECEIPT_RELEASED","INBOX_LATE_RECEIPT_IGNORED",
    "INBOX_LATE_MANUAL_RETRY","INBOX_LATE_REOPENED","INBOX_LATE_OBSOLETE_IGNORED","INBOX_LATE_CURRENT_SIGNAL","INBOX_LATE_FINAL_VISIBLE")
def listener_post_mount(j,source,run,am,detail,mode):
    # This terminal event cannot satisfy F.phases or a successful comparison.
    # Project only an exact, incomplete original test-phase prefix for held
    # reporting after the same owned invocation's bound JUnit failure.
    try:
        events=j.get("events")
        if type(events) is not list or not any(type(e) is dict and e.get("phase")=="POST_MOUNT_FAILURE" for e in events):return "NONE","NONE",[]
        if mode not in ("LEGACY","TYPED") or not F["bound"](j,source,run,"optional-ordinary-comms-crash-diagnostic") or j.get("errors")!=[] or not 9<=len(events)<=44:return "HELD_LISTENER_UNBOUND","NONE",[]
        previous=-1
        for i,e in enumerate(events,1):
            if type(e) is not dict or set(e)!={"sequence","phase","category","monotonicNs"} or type(e.get("sequence")) is not int or e["sequence"]!=i:return "HELD_LISTENER_UNBOUND","NONE",[]
            tick=e["monotonicNs"]
            if type(tick) is not int or tick<=0 or tick<previous:return "HELD_LISTENER_UNBOUND","NONE",[]
            previous=tick
        envelope=events[-1]["category"]
        if events[-1]["phase"]!="POST_MOUNT_FAILURE" or type(envelope) is not str or envelope.count("__")!=1:return "HELD_LISTENER_UNBOUND","NONE",[]
        kind,site=envelope.split("__")
        if kind not in PRE_MOUNT_FAILURES or site not in POST_SITE_PHASE:return "HELD_LISTENER_UNBOUND","NONE",[]
        ph=F["phases"](dict(j,events=events[:-1]),source,run)
        allowed=TYPED_PROBE_PHASES if mode=="TYPED" else LEGACY_PHASES
        before,after=POST_SITE_PHASE[site]
        at=POST_TEST_CHAIN.index(before)
        if not ph or ph[:7]!=F["PHASE_PREFIX"][:7] or any(v not in allowed for v in ph) or len(ph)>=len(allowed) or after in ph:return "HELD_LISTENER_UNBOUND","NONE",[]
        if tuple(v for v in ph if v in POST_TEST_CHAIN)!=POST_TEST_CHAIN[:at+1]:return "HELD_LISTENER_UNBOUND","NONE",[]
        deny=("INBOX_LATE_SECOND_READ_DENIAL","INBOX_LATE_TYPED_DENIAL_RETURNED")+PROBE_CHAIN if mode=="TYPED" else ("INBOX_LATE_SECOND_READ_DENIAL","INBOX_LATE_DENIAL_CONSTRUCTED","INBOX_LATE_DENIAL_CAUGHT")
        observed=tuple(v for v in ph if v in deny)
        cancel=tuple(v for v in ph if v in F["TYPED_CANCEL"])
        if observed!=deny[:len(observed)] or cancel!=F["TYPED_CANCEL"][:len(cancel)]:return "HELD_LISTENER_UNBOUND","NONE",[]
        if cancel and not observed:return "HELD_LISTENER_UNBOUND","NONE",[]
        if mode=="TYPED" and cancel and ("INBOX_LATE_DENY_EPOCH_ADVANCED" not in ph or ph.index("INBOX_LATE_DENY_EPOCH_ADVANCED")>=ph.index(cancel[0])):return "HELD_LISTENER_UNBOUND","NONE",[]
        if am!=b"AM_HELD\n" or detail not in BOUND_FAILURE_AM:return "HELD_LISTENER_AM_UNBOUND","NONE",[]
        if detail.startswith("UNEXPECTED_FAILURE_STACK_") and kind!="MULTIPLE" and detail.removeprefix("UNEXPECTED_FAILURE_STACK_")!=kind:return "HELD_LISTENER_AM_UNBOUND","NONE",[]
        return kind,site,ph
    except (KeyError,TypeError,ValueError,AttributeError):return "HELD_LISTENER_UNBOUND","NONE",[]
def case_outcome(mode,am,ph,ex):
    if mode=="TYPED":
        count,_,rejection=typed_phase_summary(ph)
        if count==0:return "HELD_UNBOUND_TEST"
        projected=[v for v in ph if v in F["TYPED_PHASES"]]
        if ex=="NATIVE_CRASH":return F["classify"](am,projected,ex)
        if rejection!="NONE":return "HELD_INCOMPLETE"
        return F["classify"](am,projected,ex)
    if am==b"AM_HELD\n" and ph==F["PHASE_AFTER_CONSTRUCTION"] and ex=="NATIVE_CRASH":return "LEGACY_NATIVE_EXACT"
    if ph[:2]==F["PHASE_PREFIX"][:2] and am in AM:return "LEGACY_NOT_EXACT_OR_HELD"
    return "HELD_UNBOUND_TEST"
def can_compare(legacy):
    return (legacy["outcome"]=="LEGACY_NATIVE_EXACT" and legacy["am"]=="HELD" and legacy["exit"]=="NATIVE_CRASH" and legacy["processGenerationProof"]=="VERIFIED")
def can_try_typed(legacy):
    return (legacy["outcome"]!="LEGACY_NATIVE_EXACT" or can_compare(legacy)) and legacy["preAbsent"] and legacy["freshBound"] and legacy["postAbsent"] and legacy["ownerVerified"] and legacy["postApk"] in ("EXACT","ABSENT") and legacy["am"] in AM.values()
def final_result(legacy,typed):
    if not can_try_typed(legacy) or typed["outcome"]=="NOT_EXECUTED":return "HELD_TYPED_NOT_EXECUTED"
    if typed["outcome"]=="TYPED_EXACT_ONE_COMPLETED" and typed["am"]=="EXACT_ONE_PASS" and typed["exit"]=="EXIT_SELF" and typed["processGenerationProof"]=="VERIFIED" and typed["preAbsent"] and typed["freshBound"] and typed["ownerVerified"] and typed["postAbsent"] and typed["postApk"]=="EXACT":
        return "COMPARATIVE_TYPED_COMPLETED" if can_compare(legacy) else "EXPLORATORY_TYPED_COMPLETED"
    return "TYPED_NOT_COMPLETED"
def blank(mode,outcome="NOT_EXECUTED"):
    return {"mode":mode,"outcome":outcome,"am":"NOT_OBSERVED","exit":"HELD","processGenerationProof":"HELD","preAbsent":False,"freshBound":False,"postAbsent":False,"postApk":"HELD","ownerVerified":False,"amRejection":"NOT_OBSERVED","exitRejection":"NOT_OBSERVED","exitObservedReason":"NONE","stockTeardown":"NONE","pidRejection":"NONE","phaseCount":0,"lastPhase":"NONE","phaseRejection":"NOT_OBSERVED","listenerFailureCategory":"NONE","listenerFailureStage":"NONE","phasePresence":{k:False for k in PHASE_MILESTONES}}
def run_case(a,apk,sha,mode,nonce,source,run,root):
    result=blank(mode,"HELD_PREFLIGHT")
    if not ensure_apk(a,apk,sha):return result
    p=q=None
    try:
        env=dict(os.environ,HYPOU_COMMS_DIAGNOSTIC_NONCE=nonce)
        for name,script in [("phase","monitor.py"),("exit","standalone/pid-detail-monitor.py")]:
            out=root/("comms-observations.json" if name=="phase" else "comms-exit-observations.json")
            v=subprocess.Popen([sys.executable,"-I","-B",str(ROOT/script),a[0],a[1],str(out)],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,env=env)
            if name=="phase":p=v
            else:q=v
        time.sleep(1)
        if p.poll() is not None or q.poll() is not None or not owner(a) or not exact_absent(a) or F["sha"](apk)!=sha:return result
        raw_am=adb_fixed(a,test_script(mode,nonce),timeout=130,maximum=64)
        am,detail=normalize_am(mode,raw_am);result["amRejection"]=detail
        if am not in AM:return result
        result["preAbsent"]=True;result["am"]=AM[am]
        deadline=time.monotonic()+8
        while q.poll() is None and time.monotonic()<deadline:time.sleep(.2)
        F["stop"](p);F["stop"](q)
        listener_prefix=[]
        try:
            phase_receipt=F["load"](root/"comms-observations.json")
            ph=F["phases"](phase_receipt,source,run)
            result["listenerFailureCategory"],result["listenerFailureStage"],listener_prefix=listener_pre_mount(phase_receipt,source,run,am,detail,mode)
            if result["listenerFailureCategory"]=="NONE":
                result["listenerFailureCategory"],result["listenerFailureStage"],listener_prefix=listener_post_mount(phase_receipt,source,run,am,detail,mode)
            if listener_prefix:ph=listener_prefix
        except (OSError,ValueError,AttributeError,TypeError):ph=[]
        try:
            ex_receipt=F["load"](root/"comms-exit-observations.json")
            ex=F["exit_category"](ex_receipt,source,run);result["exitRejection"]=exit_rejection(ex_receipt,source,run)
            result["pidRejection"]=pid_rejection(ex_receipt,source,run)[1];result["exitObservedReason"]=observed_exit_reason(ex_receipt,source,run)
            if ex=="OTHER_FIXED_EXIT" and result["exitObservedReason"]=="USER_REQUESTED":
                result["stockTeardown"]="HELD"
                try:result["stockTeardown"]=stock_teardown(F["load"](root/"comms-stock-observations.json"),source,run)
                except (OSError,ValueError,AttributeError,TypeError):pass
        except (OSError,ValueError,AttributeError,TypeError):ex="HELD";result["exitRejection"]="EXIT_RECEIPT_HELD"
        if mode=="TYPED":
            result["phaseCount"],result["lastPhase"],result["phaseRejection"]=typed_phase_summary(ph)
            result["phasePresence"]=phase_presence(ph)
        else:result["phaseCount"],result["lastPhase"],result["phaseRejection"]=legacy_phase_summary(ph)
        result["exit"]=ex;result["processGenerationProof"]="VERIFIED" if ex in ("NATIVE_CRASH","EXIT_SELF","OTHER_FIXED_EXIT") else "HELD"
        result["freshBound"]=ph[:2]==F["PHASE_PREFIX"][:2]
        result["ownerVerified"]=owner(a)
        result["postAbsent"]=exact_absent(a) and F["sha"](apk)==sha
        if result["postAbsent"] and owner(a):
            post=adb_fixed(a,F["APK_GUEST"].replace("__APK_SHA__",sha),maximum=32)
            result["postApk"]={b"APK_EXACT\n":"EXACT",b"APK_ABSENT\n":"ABSENT"}.get(post,"HELD")
        result["ownerVerified"]=result["ownerVerified"] and owner(a)
        if result["stockTeardown"]=="FINISHED_INSTRUMENTATION" and not (
            result["ownerVerified"] and result["preAbsent"] and result["freshBound"] and result["postAbsent"] and result["postApk"]=="EXACT" and result["processGenerationProof"]=="VERIFIED"):
            result["stockTeardown"]="HELD"
        if listener_prefix and (not result["ownerVerified"] or not result["postAbsent"] or result["postApk"]!="EXACT"):
            result["listenerFailureCategory"]="HELD_LISTENER_OWNER";result["listenerFailureStage"]="NONE"
        if not result["ownerVerified"]:result["outcome"]="HELD_OWNER_CHANGED"
        elif listener_prefix:result["outcome"]="HELD_INCOMPLETE" if mode=="TYPED" else "LEGACY_NOT_EXACT_OR_HELD"
        else:result["outcome"]=case_outcome(mode,am,ph,ex)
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
        "testMethod":F["CASE"],"apkSha256":sha,"instrumentationTargetSdk":35,"instrumentationManifestVerified":True,"distinctNonceInvocationsVerified":distinct and legacy["preAbsent"] and typed["preAbsent"],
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
        if F["host_binding"](a[2],a[3])!=a[4]:return 3
        try:os.kill(a[2],signal.SIGTERM)
        except OSError:return 4
        deadline=time.monotonic()+8
        while p.exists() and time.monotonic()<deadline:time.sleep(.2)
    if p.exists():return 5
    return confirm_empty_after_owned_exit(a,p)
# Host ADB retires its transport asynchronously after the owned emulator exits.
# Only the exact old singleton may still be retiring; no additional emulator
# or device command, no new signal, and never accept a nonempty list.
_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p):
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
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
CLEANUP_CATEGORIES={"0":"CLEANUP_VERIFIED","2":"CLEANUP_OWNER_HELD","3":"CLEANUP_GENERATION_HELD","4":"CLEANUP_SIGNAL_HELD","5":"CLEANUP_PROCESS_HELD","6":"CLEANUP_DEVICE_LIST_HELD","7":"CLEANUP_UNCLASSIFIED_HELD"}
def stock_completion_evidence(r,cleaned,rc):
    # Separate diagnostic observation; never changes final_result, exit reason,
    # comparison completion, workflow success, ordinary gate or tranche B.
    try:
        t=r["typed"];l=r["legacy"]
        if type(r.get("schema")) is not int or r["schema"]!=1 or r.get("scope")!="optional-standalone-comms-typed-result" or r.get("runAttempt")!="1":return "HELD"
        if cleaned!="0" or rc!="0" or any(r.get(k) is not False for k in ("ordinaryGateValidated","trancheBAllowed","production","provider","physical","persistentStateExplicitlyCleared")):return "HELD"
        if any(r.get(k) is not True for k in ("diagnosticOnly","instrumentationManifestVerified","sameOwnedAvdVerified","distinctNonceInvocationsVerified")) or type(r.get("instrumentationTargetSdk")) is not int or r["instrumentationTargetSdk"]!=35:return "HELD"
        if not can_try_typed(l) or t.get("mode")!="TYPED" or t.get("outcome")!="TYPED_BODY_COMPLETE_OTHER_EXIT" or t.get("am")!="EXACT_ONE_PASS" or t.get("amRejection")!="NONE" or t.get("exit")!="OTHER_FIXED_EXIT" or t.get("exitObservedReason")!="USER_REQUESTED" or t.get("exitRejection")!="NONE" or t.get("stockTeardown")!="FINISHED_INSTRUMENTATION" or t.get("processGenerationProof")!="VERIFIED":return "HELD"
        if any(t.get(k) is not True for k in ("preAbsent","freshBound","ownerVerified","postAbsent")) or t.get("postApk")!="EXACT":return "HELD"
        if type(t.get("phaseCount")) is not int or t["phaseCount"]!=TYPED_PROBE_COUNT or t.get("phaseRejection")!="NONE" or t.get("lastPhase")!="INBOX_LATE_FINAL_VISIBLE" or t.get("listenerFailureCategory")!="NONE" or t.get("listenerFailureStage")!="NONE":return "HELD"
        presence=t["phasePresence"]
        if type(presence) is not dict or set(presence)!=set(PHASE_MILESTONES) or any(v is not True for v in presence.values()):return "HELD"
        if r.get("result")!="TYPED_NOT_COMPLETED" or final_result(l,t)!="TYPED_NOT_COMPLETED":return "HELD"
        return "EXACT_ONE_PASS_33_FINISHED_INSTRUMENTATION"
    except (KeyError,TypeError,ValueError,AttributeError):return "HELD"
def finish(cleaned,rc):
    source,run=source_run()
    if cleaned not in CLEANUP_CATEGORIES or rc not in ("0","2"):return 2
    out=Path(os.environ["RUNNER_TEMP"])/"hypou-standalone-receipt.json"
    try:r=F["load"](private_dir()/"observation.json")
    except (OSError,ValueError):
        r={"schema":1,"scope":"optional-standalone-comms-typed-result","source":source,"runId":run,"runAttempt":"1","diagnosticOnly":True,"ordinaryGateValidated":False,"production":False,"provider":False,"physical":False,"trancheBAllowed":False,"result":"HELD_NO_OBSERVATION"}
    if r.get("source")!=source or r.get("runId")!=run or r.get("ordinaryGateValidated") is not False or r.get("trancheBAllowed") is not False:return 2
    if r.get("result") in ("COMPARATIVE_TYPED_COMPLETED","EXPLORATORY_TYPED_COMPLETED"):
        try:consistent=final_result(r["legacy"],r["typed"])==r["result"] and r.get("sameOwnedAvdVerified") is True and r.get("distinctNonceInvocationsVerified") is True
        except (KeyError,TypeError):consistent=False
        if not consistent:r["result"]="HELD_RECEIPT_CONSISTENCY"
    r["cleanupCategory"]=CLEANUP_CATEGORIES[cleaned]
    r["cleanupVerified"]=cleaned=="0"
    if cleaned!="0":r["result"]="HELD_CLEANUP"
    r["stockCompletionEvidence"]=stock_completion_evidence(r,cleaned,rc)
    write(out,r)
    return 0 if rc=="0" and cleaned=="0" and r["result"]=="COMPARATIVE_TYPED_COMPLETED" and r.get("sameOwnedAvdVerified") is True and r.get("distinctNonceInvocationsVerified") is True else 2
def main(argv):
    if argv==["--history"]:return 0 if verify_history() else 2
    if argv==["--manifest35"]:
        source_run();local_apk();print("COMMS_TEST_APK_TARGET35_VERIFIED");return 0
    if len(argv)==6 and argv[0] in ("--observe","--cleanup"):
        a=owner_args(argv[1:])
        return observe(a) if argv[0]=="--observe" else cleanup(a)
    if len(argv)==3 and argv[0]=="--finish":return finish(*argv[1:])
    return 7 if argv[:1]==["--cleanup"] else 2
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (OSError,ValueError,KeyError,AttributeError,TypeError,subprocess.SubprocessError):sys.exit(7 if sys.argv[1:2]==["--cleanup"] else 2)
