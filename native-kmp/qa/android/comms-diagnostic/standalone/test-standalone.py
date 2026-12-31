"""Pure source fixtures; no emulator, ADB, provider, SQL, network or writes."""
import copy,json,runpy,sys,subprocess,os,time
from pathlib import Path
def test_boot_pid(boot):
    def one(prefix):
        rows=[x for x in boot.splitlines() if x.startswith(prefix)]
        assert len(rows)==1
        return rows[0]
    selected=[one('generation="$(python3 '),one('[[ "$generation" =~ '),one('args=('),
              one('strict_stop() '),one('python3 -I -B qa/android/comms-diagnostic/standalone/standalone.py --observe '),
              one('python3 -I -B qa/android/comms-diagnostic/standalone/standalone.py --cleanup '),one('case "$cleanup_rc" ')]
    assert selected[0].endswith(' --bind "$pid" "$$")" || exit 2')
    assert selected[2]=='args=("$adb_bin" "$ANDROID_SERIAL" "$pid" "$$" "$generation")'
    assert boot.count('"$$"')==2
    stub=r"""
set -euo pipefail
[[ "$$" =~ ^[1-9][0-9]*$ ]]
pid=65432; adb_bin=/sdk/adb; ANDROID_SERIAL=emulator-5556
observe_rc=0; cleanup_rc=0; observed=0; cleaned=0; cleanup_mock_rc=0
python3() {
  [[ "$1" == -I && "$2" == -B ]] || return 99
  case "$4" in
    --bind)
      [[ "$#" == 6 && "$3" == qa/android/comms-diagnostic/fresh-process.py && "$5" == "$pid" && "$6" == "$$" ]] || return 99
      printf '56789\n';;
    --observe|--cleanup)
      [[ "$#" == 9 && "$3" == qa/android/comms-diagnostic/standalone/standalone.py &&
         "$5" == "$adb_bin" && "$6" == "$ANDROID_SERIAL" && "$7" == "$pid" && "$8" == "$$" && "$9" == "$generation" ]] || return 99
      if [[ "$4" == --observe ]]; then observed=1; else cleaned=1; return "$cleanup_mock_rc"; fi;;
    *) return 99;;
  esac
}
"""
    verify=r"""
[[ "$observe_rc" == 0 && "$cleanup_rc" == 0 && "$observed" == 1 && "$cleaned" == 1 ]]
cleaned=0
strict_stop
[[ "$cleaned" == 1 ]]
"""
    matrix=r"""
for c in 2 3 4 5 6 7 99; do
  cleanup_mock_rc=$c;cleanup_rc=0
"""+selected[-2]+"\n"+selected[-1]+r"""
  case "$c" in 2|3|4|5|6) [[ "$cleanup_rc" == "$c" ]];; *) [[ "$cleanup_rc" == 7 ]];; esac
done
"""
    subprocess.run(["bash","-c",stub+"\n"+"\n".join(selected)+"\n"+verify+"\n"+matrix],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def test_am_rejections(S):
    F=S["F"]
    cl,te=F["CLASS"],F["METHOD"]
    def block(code,stream):
        return f"INSTRUMENTATION_STATUS: class={cl}\nINSTRUMENTATION_STATUS: current=1\nINSTRUMENTATION_STATUS: id=AndroidJUnitRunner\nINSTRUMENTATION_STATUS: numtests=1\nINSTRUMENTATION_STATUS: stream={stream}\nINSTRUMENTATION_STATUS: test={te}\nINSTRUMENTATION_STATUS_CODE: {code}\n"
    valid=block(1,"\n"+cl+":")+block(0,".")+"INSTRUMENTATION_RESULT: stream=\n\nTime: 1.2\n\nOK (1 test)\n\nINSTRUMENTATION_CODE: -1\n"
    stub=r"""
pidof(){ [[ "$*" == app.hypou.comms.kmp.test ]] || return 99; printf '%s' "$PID_OUT"; return "$PID_RC"; }
toybox(){ [[ "$1" == timeout ]] || return 99; printf '%s' "$AM_OUT"; return "$AM_RC"; }
"""
    old=F["TEST_GUEST"].replace("__NONCE__","a"*32)
    new=S["test_script"]("TYPED","a"*32)
    legacy=S["test_script"]("LEGACY","a"*32)
    assert all(len(("AM_HELD_"+k+"\n").encode("ascii"))<=64 for k in S["AM_REJECTIONS"])
    def run(s,out,rc=0,pidout="",pidrc=1):
        p=subprocess.run(["bash","-c",stub+s],env=dict(os.environ,AM_OUT=out,AM_RC=str(rc),PID_OUT=pidout,PID_RC=str(pidrc)),stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,check=True)
        return p.stdout
    assert run(old,valid)==run(new,valid)==run(legacy,valid)==b"AM_EXACT_ONE_PASS\n"
    seen=set()
    for out,rc in [(x,0) for x in (valid[:-1],valid.replace(cl,"foreign"),valid.replace(te,"foreign"),valid.replace("numtests=1","numtests=2"),valid.replace("INSTRUMENTATION_STATUS_CODE: 0","INSTRUMENTATION_STATUS_CODE: -2"),valid+valid,valid+"private\n",valid.replace("OK (1 test)","OK (2 tests)"),valid.replace("INSTRUMENTATION_CODE: -1","INSTRUMENTATION_CODE: 0"),valid.replace("current=1","current=2"),valid+"__END_HYPOU_ISOLATED__\n",valid.replace("INSTRUMENTATION_STATUS: current=1\n","INSTRUMENTATION_STATUS: current=1\nINSTRUMENTATION_STATUS: current=1\n",1),valid.replace("INSTRUMENTATION_STATUS: current=1\n","",1),block(1,"\n"+cl+":")+block(0,"."),valid+"x"*5000+"\n")]+[(valid,124)]:
        assert run(old,out,rc)==b"AM_HELD\n"
        am,detail=S["normalize_am"]("TYPED",run(new,out,rc))
        assert S["normalize_am"]("LEGACY",run(legacy,out,rc))==(am,detail)
        assert am==b"AM_HELD\n" and detail in S["AM_REJECTIONS"]
        seen.add(detail)
    assert {"AFTER_SENTINEL","AFTER_FINAL","OUTPUT_BOUND","STATUS_DUPLICATE","STATUS_FIELDS","UNEXPECTED_RECORD","FINAL_MISSING","PIPE"}<=seen
    # Exact Android15 ActivityManager canceled instrumentation report, no native claim.
    prefix=block(1,"\n"+cl+":")
    failure=block(-2,".")
    error=block(-1,".")
    variants=[
        (prefix+"INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n","UNEXPECTED_CRASH_CANCELED"),
        (prefix+"INSTRUMENTATION_RESULT: shortMsg=Process crashed.\n","UNEXPECTED_CRASH_TEXT_ONLY"),
        (prefix+"INSTRUMENTATION_CODE: 0\n","UNEXPECTED_CANCELED_ONLY"),
        (prefix+failure,"UNEXPECTED_FAILURE_STATUS"),
        (prefix+error,"UNEXPECTED_ERROR_STATUS"),
        (prefix+"INSTRUMENTATION_STATUS: stack=PRIVATE_TEST_SENTINEL\n","UNEXPECTED_STACK_FIELD"),
        (prefix+failure+"INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n","UNEXPECTED_CRASH_AND_STATUS"),
        (prefix+"INSTRUMENTATION_RESULT: shortMsg=Process crashed. PRIVATE_TEST_SENTINEL\n","UNEXPECTED_RECORD")]
    for out,wanted in variants:
        assert run(old,out)==b"AM_HELD\n"
        result=run(new,out)
        assert b"PRIVATE_TEST_SENTINEL" not in result
        assert S["normalize_am"]("TYPED",result)==S["normalize_am"]("LEGACY",run(legacy,out))==(b"AM_HELD\n",wanted)
    # Only a unique exact first stack class on a single already bound
    # JUnit failure status. Stack text and tab-indented frames stay held.
    stack_classes={
        "java.lang.AssertionError":"ASSERTION",
        "org.junit.ComparisonFailure":"COMPARISON",
        "java.lang.IllegalStateException":"ILLEGAL_STATE",
        "androidx.compose.ui.test.ComposeTimeoutException":"COMPOSE_TIMEOUT",
        "androidx.compose.ui.test.junit4.android.ComposeNotIdleException":"COMPOSE_NOT_IDLE",
        "androidx.test.espresso.AppNotIdleException":"APP_NOT_IDLE"}
    def with_stack(name, suffix=": PRIVATE_TEST_SENTINEL", code=-2):
        return block(code,".").replace(f"INSTRUMENTATION_STATUS_CODE: {code}\n",
            "INSTRUMENTATION_STATUS: stack="+name+suffix+"\n\tat a.b.c(Private.java:1)\n"+f"INSTRUMENTATION_STATUS_CODE: {code}\n")
    for clazz,category in stack_classes.items():
        for suffix in ("",": PRIVATE_TEST_SENTINEL"):
            out=prefix+with_stack(clazz,suffix)
            expected=(b"AM_HELD\n","UNEXPECTED_FAILURE_STACK_"+category)
            assert run(old,out)==b"AM_HELD\n"
            for mode,script in (("TYPED",new),("LEGACY",legacy)):
                observed=run(script,out);assert b"PRIVATE_TEST_SENTINEL" not in observed and b"Private.java" not in observed
                assert S["normalize_am"](mode,observed)==expected
    exact=prefix+with_stack("java.lang.AssertionError")
    rejected=[
        prefix+with_stack("private.Unknown"),
        prefix+with_stack("java.lang.AssertionErrorSuffix"),
        prefix+with_stack("java.lang.AssertionError",":missing-space"),
        prefix+with_stack("java.lang.AssertionError",code=-1),
        exact.replace("INSTRUMENTATION_STATUS: stack=", "INSTRUMENTATION_STATUS: stack=java.lang.AssertionError\nINSTRUMENTATION_STATUS: stack=",1),
        exact.replace("INSTRUMENTATION_STATUS: current=1\n","INSTRUMENTATION_STATUS: current=2\n",1),
        exact.replace("INSTRUMENTATION_STATUS: current=1\n","INSTRUMENTATION_STATUS: current=1\nINSTRUMENTATION_STATUS: current=1\n",1),
        exact.replace("INSTRUMENTATION_STATUS: stream=.\n","",1),
        exact.replace(f"INSTRUMENTATION_STATUS: test={te}\n","INSTRUMENTATION_STATUS: test=foreign\n",1),
        exact.replace("INSTRUMENTATION_STATUS_CODE: -2\n","INSTRUMENTATION_STATUS_CODE: -2\nINSTRUMENTATION_STATUS_CODE: -2\n"),
        exact+"INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0\n",
        exact[:-1],
        exact+"x"*5000+"\n",
        prefix+failure+"INSTRUMENTATION_STATUS: stack=java.lang.AssertionError\n",
    ]
    for out in rejected:
        assert run(old,out)==b"AM_HELD\n"
        for mode,script in (("TYPED",new),("LEGACY",legacy)):
            observed=run(script,out);assert b"PRIVATE_TEST_SENTINEL" not in observed
            am,detail=S["normalize_am"](mode,observed)
            assert am==b"AM_HELD\n" and not detail.startswith("UNEXPECTED_FAILURE_STACK_")
    for pidout,pidrc in [("1234\n",0),("",2),("\n",1)]:
        assert run(old,valid,pidout=pidout,pidrc=pidrc)==run(new,valid,pidout=pidout,pidrc=pidrc)==b"PRE_LIVE_OR_HELD\n"
    for raw in (b"AM_HELD_PRIVATE\n",b"AM_HELD_PIPE\nextra",b"AM_HELD\n",b"AM_HELD_PIPE\r\n"):
        assert S["normalize_am"]("TYPED",raw)==(b"","TRANSPORT_HELD")
    assert S["normalize_am"]("LEGACY",b"AM_HELD_PIPE\n")== (b"AM_HELD\n","PIPE")
    assert S["normalize_am"]("OTHER",b"AM_EXACT_ONE_PASS\n")== (b"","TRANSPORT_HELD")
def test_cleanup(S):
    g=S["cleanup"].__globals__;F=g["F"];old=(g["owner"],g["Path"],F["host_binding"],F["fixed_command"],subprocess.run,os.kill,time.monotonic,time.sleep)
    state={};calls=[]
    class Proc:
        def __truediv__(self,v):return self
        def exists(self):return state["present"]
    def fake_run(argv,**kwargs):
        assert argv==["/sdk/adb","-s","emulator-5556","emu","kill"];calls.append("emu")
    def fake_kill(pid,sig):
        assert pid==123 and sig==15;calls.append("signal")
        if state["signalError"]:raise OSError("synthetic")
        if state["signalGone"]:state["present"]=False
    def devices(argv,**kwargs):
        assert argv==["/sdk/adb","devices"];calls.append("list");return state["devices"]
    def clock():
        state["clock"]+=10 if state["present"] else .01;return state["clock"]
    try:
        g["owner"]=lambda a:state["owner"];g["Path"]=lambda p:Proc();F["host_binding"]=lambda p,q:state["generation"];F["fixed_command"]=devices
        subprocess.run=fake_run;os.kill=fake_kill;time.monotonic=clock;time.sleep=lambda seconds:None
        base=dict(owner=True,present=False,generation="456",signalError=False,signalGone=False,devices=b"List of devices attached\n\n",clock=0)
        for changes,rc,want in [
            (dict(owner=False),2,[]),({},0,["emu","list"]),(dict(devices=b"List of devices attached\nemulator-5556\toffline\n\n"),6,["emu","list","list","list","list"]),(dict(devices=b""),6,["emu","list"]),
            (dict(present=True,generation="other"),3,["emu"]),(dict(present=True,signalError=True),4,["emu","signal"]),(dict(present=True),5,["emu","signal"]),
            (dict(present=True,signalGone=True),0,["emu","signal","list"])]:
            state.clear();state.update(base);state.update(changes);calls.clear()
            assert S["cleanup"](("/sdk/adb","emulator-5556",123,321,"456"))==rc and calls==want
    finally:
        g["owner"],g["Path"],F["host_binding"],F["fixed_command"],subprocess.run,os.kill,time.monotonic,time.sleep=old
def test_cleanup_poll(S):
    g=S["confirm_empty_after_owned_exit"].__globals__;F=g["F"]
    old=(F["fixed_command"],time.monotonic,time.sleep)
    empty=b"List of devices attached\n\n"
    offline=b"List of devices attached\nemulator-5556\toffline\n\n"
    live=b"List of devices attached\nemulator-5556\tdevice\n\n"
    foreign=b"List of devices attached\nforeign\tdevice\n\n"
    multiple=b"List of devices attached\nemulator-5556\toffline\nforeign\tdevice\n\n"
    state={};seen=[]
    class Proc:
        def exists(self):
            return state["present"]
    def clock():return state["clock"]
    def sleep(seconds):
        assert 0<seconds<=.2;state["clock"]+=seconds
    def devices(argv,timeout,maximum):
        assert argv==["/sdk/adb","devices"] and 0<timeout<=1.0 and maximum==128
        seen.append("list");state["clock"]+=state["cost"]
        if state["reappear"]==len(seen):state["present"]=True
        return state["rows"].pop(0)
    a=("/sdk/adb","emulator-5556",123,321,"456")
    try:
        F["fixed_command"]=devices;time.monotonic=clock;time.sleep=sleep
        fixtures=[
            ([empty],0,1,False,0,.05),
            ([offline,empty],0,2,False,0,.05),
            ([live,offline,live,empty],0,4,False,0,.05),
            ([offline]*4,6,4,False,0,.05),
            ([foreign],6,1,False,0,.05),
            ([multiple],6,1,False,0,.05),
            ([b""],6,1,False,0,.05),
            ([b"List of devices attached\n"],6,1,False,0,.05),
            ([b"List of devices attached\nemulator-5556\tunknown\n\n"],6,1,False,0,.05),
            ([offline,foreign],6,2,False,0,.05),
            ([empty],5,0,True,0,.05),
            ([empty],5,1,False,1,.05),
            ([offline,empty],5,2,False,2,.05),
            ([offline]*3+[empty],6,4,False,0,1.0),
            ([empty],6,1,False,0,4.1),
        ]
        for rows,rc,n,present,reappear,cost in fixtures:
            state.clear();state.update(rows=list(rows),present=present,reappear=reappear,cost=cost,clock=0);seen.clear()
            assert S["confirm_empty_after_owned_exit"](a,Proc())==rc
            assert len(seen)==n
    finally:F["fixed_command"],time.monotonic,time.sleep=old
def test_pid_monitor(P,E,S):
    old=E["GUEST"];new=P["patch_guest"](old)
    assert old[old.index("get_date() {"):old.index("current=$(get_pid); rc=$?")] == new[new.index("get_date() {"):new.index("current=$(get_pid); rc=$?")]
    assert E["NATIVE_AWK"] and new.count("__NATIVE_AWK__")==old.count("__NATIVE_AWK__")
    tail=old[old.index("get_date() {"):].replace('*) emit HELD_PID_INITIAL_AMBIGUOUS;;','*) emit_pid_ambiguity HELD_PID_INITIAL_AMBIGUOUS "$current";;').replace('else emit HELD_PID_POLL_AMBIGUOUS','else emit_pid_ambiguity HELD_PID_POLL_AMBIGUOUS "$current"')
    assert tail==new[new.index("get_date() {"):]
    def get(s):
        return s[s.index("get_pid() {"):s.index("get_date() {")]
    stub=r"""
export LC_ALL=C
package=app.hypou.comms.kmp.test
pid=${BOUND_PID:-}
pidof(){ [[ "$*" == "$package" ]] || return 99; printf '%s' "$PID_OUT"; return "$PID_RC"; }
"""
    def run(s,out,rc,emitter=""):
        script=stub+get(s)+'\nvalue=$(get_pid); rc=$?; printf "%s|%s\\n" "$value" "$rc"'
        p=subprocess.run(["bash","-c",script],env=dict(os.environ,PID_OUT=out,PID_RC=str(rc),BOUND_PID=emitter),stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,check=True)
        return p.stdout
    for value,rc,want in [("123\n",0,b"123|0\n"),("999999999\n",0,b"999999999|0\n"),("",1,b"|1\n")]:
        assert run(old,value,rc)==run(new,value,rc)==want
        assert run(old,value,rc,"123")==run(new,value,rc,"123")==want
    cases=[("123 456\n",0,"MULTI_CANONICAL"),("123\n",1,"STATUS_MISMATCH"),("",0,"EMPTY_STATUS"),("",2,"EMPTY_STATUS"),("123",0,"MISSING_LF"),(" 123\n",0,"SCALAR_FORMAT"),("123\t456\n",0,"SCALAR_FORMAT"),("0\n",0,"SCALAR_FORMAT"),("123\n456\n",0,"LINE_SHAPE"),("123456789 "*4+"\n",0,"CAP"),("\n",1,"LINE_SHAPE")]
    for out,rc,detail in cases:
        assert run(old,out,rc)==b"|2\n"
        assert run(new,out,rc)==(detail+"|2\n").encode("ascii")
    # Exact original READY emitter membership only; all remain old rc2 HOLD.
    members=[
        ("123 456\n",0,"123","MULTI_EMITTER_PRESENT"),
        ("123 456\n",0,"456","MULTI_EMITTER_PRESENT"),
        ("123 456\n",0,"45","MULTI_EMITTER_ABSENT"),
        ("123 456\n",0,"1234","MULTI_EMITTER_ABSENT"),
        ("123 123\n",0,"123","MULTI_EMITTER_AMBIGUOUS"),
        ("123 456 456\n",0,"123","MULTI_EMITTER_AMBIGUOUS"),
        ("123 456\n",0,"0123","MULTI_CANONICAL"),
        ("123 456\n",0,"","MULTI_CANONICAL"),
        ("123 456\n",1,"123","LINE_SHAPE"),
        ("123 456 789\n",0,"789","MULTI_EMITTER_PRESENT")]
    for out,rc,emitter,detail in members:
        assert run(old,out,rc,emitter)==b"|2\n"
        assert run(new,out,rc,emitter)==(detail+"|2\n").encode("ascii")
    for prefix in P["PREFIXES"]:
        for detail in (*P["PID_REJECTIONS"],"PRIVATE"):
            cmd='emit(){ printf "EXIT=%s\\n" "$1"; }\n'+get(new)+'\nemit_pid_ambiguity "$1" "$2"'
            result=subprocess.run(["bash","-c",cmd,"fixture",prefix,detail],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,check=True).stdout
            expected=prefix if detail=="PRIVATE" else prefix+"_"+detail
            assert result==("EXIT="+expected+"\n").encode("ascii")
    g=E["classify_observations"].__globals__;oldvalues=g["VALUES"]
    try:
        g["VALUES"]=oldvalues|frozenset(p+"_"+d for p in P["PREFIXES"] for d in P["PID_REJECTIONS"])
        for p in P["PREFIXES"]:
            for d in P["PID_REJECTIONS"]:
                reason=p+"_"+d
                assert E["classify_observations"](("EXIT="+reason+"\n").encode())[0]==reason
                receipt={"schema":1,"scope":"optional-ordinary-comms-guest-exit-reason","diagnosticOnly":True,"ordinaryGateValidated":False,"source":"a"*40,"runId":"1","runAttempt":"1","reason":reason}
                assert S["F"]["exit_category"](receipt,"a"*40,"1")=="HELD"
                assert S["pid_rejection"](receipt,"a"*40,"1")== (p,d)
                assert S["exit_rejection"](receipt,"a"*40,"1")==p
                assert S["pid_rejection"](receipt,"b"*40,"1")==("NONE","NONE")
        for r in oldvalues:assert E["classify_observations"](("EXIT="+r+"\n").encode())[0]==r
        for bad in ("HELD_PID_POLL_AMBIGUOUS_PRIVATE","HELD_PID_POLL_AMBIGUOUS_CAP\nprivate"):
            assert E["classify_observations"](("EXIT="+bad+"\n").encode())[0]=="HELD_GUEST_OUTPUT"
    finally:g["VALUES"]=oldvalues
    wrapper=P["run"].__globals__;original=wrapper["runpy"].run_path
    oldguest=g["GUEST"];module=dict(E);module["main"]=lambda:1
    try:
        wrapper["runpy"].run_path=lambda path:module
        assert P["run"]()==1 and g["GUEST"]==P["patch_stock_guest"](new)
    finally:
        wrapper["runpy"].run_path=original;g["GUEST"]=oldguest;g["VALUES"]=oldvalues
def test_stock_termination(P,E,S):
    old=E["GUEST"];patched=P["patch_stock_guest"](old)
    assert old.count("dumpsys -t 1 activity exit-info")==patched.count("dumpsys -t 1 activity exit-info")==1
    assert old.count("head -c 65537")==patched.count("head -c 65537") and old.count("__NATIVE_AWK__")==patched.count("__NATIVE_AWK__")
    def checker(script):
        a=script.index("reason=$(printf")
        a=script.index(" -v end=",a)
        a=script.index("'\n",a)+2
        b=script.index("}') || emit HELD_DUMP",a)+1
        return script[a:b]
    pkg="app.hypou.comms.kmp.test"
    header="ACTIVITY MANAGER PROCESS EXIT INFO (dumpsys activity exit-info)\n  package: "+pkg+"\n"
    rec="        ApplicationExitInfo #0:\n"
    ts="          timestamp=2026-12-31 06:00:02.001 pid=123 realUid=10000 packageUid=10000 definingUid=10000 user=0\n"
    process="          process="+pkg+" reason=10 (USER REQUESTED) subreason=21 (FORCE STOP) status=0\n"
    detail="          importance=100 pss=0.00 rss=12MB description=stop "+pkg+" due to finished inst state=empty trace=null\n"
    exact=header+rec+ts+process+detail
    def run(script,raw,pkg=pkg):
        return subprocess.run(["awk","-v","pkg="+pkg,"-v","pid=123","-v","start=2026-12-31 06:00:01","-v","end=2026-12-31 06:00:04",checker(script)],
            input=raw.encode("ascii"),stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,check=True,env=dict(os.environ,LC_ALL="C")).stdout
    assert run(old,exact)==b"USER_REQUESTED\n"
    assert run(patched,exact)==b"USER_REQUESTED|FINISHED_INSTRUMENTATION\n"
    for alt in [exact.replace(detail,""),exact+detail,exact+"  description=other\n",exact.replace("finished inst","finished instr"),exact.replace("state=empty","state=1 bytes"),exact.replace("trace=null","trace=/other"),exact.replace("subreason=21 (FORCE STOP)","subreason=0 (UNKNOWN)"),
                exact.replace("description=stop "+pkg,"description=stop app.hypou.comms.kmp"),exact.replace("description=stop","description=other stop"),
                exact.replace(process+detail,detail+process),exact.replace("importance=100","importance=100x")]:
        assert run(patched,alt)==run(old,alt)==b"USER_REQUESTED\n"
    for alt in [exact.replace("pid=123","pid=999"),exact.replace("06:00:02.001","06:00:01.999"),exact+rec+ts+process+detail,
                exact.replace("  package: "+pkg,"  package: foreign"),exact.replace("process="+pkg,"process=foreign"),exact+process]:
        assert run(patched,alt)==run(old,alt) and run(patched,alt).startswith(b"HELD")
    stale=rec+ts.replace("pid=123","pid=999")+process+detail
    assert run(patched,header+stale+rec+ts+process)==run(old,header+stale+rec+ts+process)==b"USER_REQUESTED\n"
    assert run(patched,header+stale+rec+ts+process+detail)==b"USER_REQUESTED|FINISHED_INSTRUMENTATION\n"
    main=exact.replace(pkg,"app.hypou.comms.kmp")
    assert run(patched,main,"app.hypou.comms.kmp")==run(old,main,"app.hypou.comms.kmp")==b"USER_REQUESTED\n"
    original=E["classify_observations"]
    assert P["classify_stock"](b"EXIT=USER_REQUESTED\nSTOCK=FINISHED_INSTRUMENTATION\n",original)==(original(b"EXIT=USER_REQUESTED\n"),"FINISHED_INSTRUMENTATION")
    for raw in [b"EXIT=USER_REQUESTED\n",b"EXIT=USER_REQUESTED\nSTOCK=PRIVATE\n",b"EXIT=USER_REQUESTED\nSTOCK=FINISHED_INSTRUMENTATION\nprivate\n",
                b"EXIT=CRASH_NATIVE\n",b"EXIT=EXIT_SELF\nSTOCK=FINISHED_INSTRUMENTATION\n",b"EXIT=USER_REQUESTED\r\nSTOCK=FINISHED_INSTRUMENTATION\r\n"]:
        assert P["classify_stock"](raw,original)==(original(raw),"NONE")
    # Guest stock marker is projected into a separate fixed receipt; fake
    # Path/stream only, no actual filesystem writes.
    import io
    from types import SimpleNamespace
    class Sink(io.StringIO):
        def __exit__(self,*args):return False
    class FakeOut:
        name="comms-exit-observations.json"
        parent=SimpleNamespace(is_symlink=lambda:False)
        def __init__(self,receipt):self.receipt=receipt;self.sink=Sink();self.opened=False
        def is_symlink(self):return False
        def is_file(self):return True
        def stat(self):return SimpleNamespace(st_size=500)
        def read_text(self,encoding):assert encoding=="utf-8";return json.dumps(self.receipt)
        def with_name(self,name):assert name=="comms-stock-observations.json";return self
        def open(self,mode,encoding):assert mode=="x" and encoding=="utf-8";self.opened=True;return self.sink
    pg=P["write_stock_detail"].__globals__;saved=pg["os"]
    fakeenv={"GITHUB_SHA":"a"*40,"GITHUB_RUN_ID":"1","GITHUB_RUN_ATTEMPT":"1"}
    try:
        pg["os"]=SimpleNamespace(environ=fakeenv)
        base={"schema":1,"scope":"optional-ordinary-comms-guest-exit-reason","diagnosticOnly":True,"ordinaryGateValidated":False,
            "source":"a"*40,"runId":"1","runAttempt":"1","reason":"USER_REQUESTED"}
        out=FakeOut(base);P["write_stock_detail"](out)
        assert out.opened and S["stock_teardown"](json.loads(out.sink.getvalue()),"a"*40,"1")=="FINISHED_INSTRUMENTATION"
        for k,v in [("schema",True),("diagnosticOnly",1),("ordinaryGateValidated",0),("reason","CRASH_NATIVE"),("source","b"*40),("runId","2"),("runAttempt","2"),("raw","private")]:
            out=FakeOut(dict(base,**{k:v}));P["write_stock_detail"](out);assert not out.opened
    finally:pg["os"]=saved
    source="a"*40;runid="1"
    receipt={"schema":1,"scope":"optional-standalone-comms-stock-termination","diagnosticOnly":True,"ordinaryGateValidated":False,
        "source":source,"runId":runid,"runAttempt":"1","exitReason":"USER_REQUESTED","stockCategory":"FINISHED_INSTRUMENTATION"}
    assert S["stock_teardown"](receipt,source,runid)=="FINISHED_INSTRUMENTATION"
    for k,v in [("schema",True),("diagnosticOnly",1),("ordinaryGateValidated",0),("scope","foreign"),("source","b"*40),("runId","2"),
                ("runAttempt","2"),("exitReason","EXIT_SELF"),("stockCategory","PRIVATE"),("raw","private")]:
        b=dict(receipt);b[k]=v;assert S["stock_teardown"](b,source,runid)=="HELD"
    l=S["blank"]("LEGACY");l.update(outcome="LEGACY_NOT_EXACT_OR_HELD",am="HELD",exit="OTHER_FIXED_EXIT",processGenerationProof="VERIFIED",
        preAbsent=True,freshBound=True,postAbsent=True,postApk="EXACT",ownerVerified=True)
    t=S["blank"]("TYPED");t.update(outcome="TYPED_BODY_COMPLETE_OTHER_EXIT",am="EXACT_ONE_PASS",amRejection="NONE",exit="OTHER_FIXED_EXIT",exitObservedReason="USER_REQUESTED",
        exitRejection="NONE",stockTeardown="FINISHED_INSTRUMENTATION",processGenerationProof="VERIFIED",preAbsent=True,freshBound=True,postAbsent=True,postApk="EXACT",
        ownerVerified=True,phaseCount=33,lastPhase="INBOX_LATE_FINAL_VISIBLE",phaseRejection="NONE",phasePresence={k:True for k in S["PHASE_MILESTONES"]})
    r={"schema":1,"scope":"optional-standalone-comms-typed-result","runAttempt":"1","diagnosticOnly":True,"ordinaryGateValidated":False,"production":False,
        "provider":False,"physical":False,"trancheBAllowed":False,"persistentStateExplicitlyCleared":False,"instrumentationTargetSdk":35,"instrumentationManifestVerified":True,
        "sameOwnedAvdVerified":True,"distinctNonceInvocationsVerified":True,"legacy":l,"typed":t,"result":"TYPED_NOT_COMPLETED"}
    classify=S["stock_completion_evidence"]
    assert classify(r,"0","0")=="EXACT_ONE_PASS_33_FINISHED_INSTRUMENTATION"
    assert S["final_result"](l,t)=="TYPED_NOT_COMPLETED"
    for k,v in [("outcome","HELD_INCOMPLETE"),("am","HELD"),("amRejection","UNKNOWN"),("exit","EXIT_SELF"),("exitObservedReason","NONE"),("exitRejection","HELD"),
                ("stockTeardown","HELD"),("processGenerationProof","HELD"),("preAbsent",False),("freshBound",False),("ownerVerified",False),("postAbsent",False),
                ("postApk","ABSENT"),("phaseCount",31),("phaseRejection","PHASE_COUNT"),("lastPhase","INBOX_LATE_OBSOLETE_CALL_RETURNED"),
                ("listenerFailureCategory","ASSERTION"),("listenerFailureStage","DENIAL_WAIT"),("phasePresence",{})]:
        b=copy.deepcopy(r);b["typed"][k]=v;assert classify(b,"0","0")=="HELD"
    for k in S["PHASE_MILESTONES"]:
        b=copy.deepcopy(r);b["typed"]["phasePresence"][k]=False;assert classify(b,"0","0")=="HELD"
    for k,v in [("schema",True),("scope","foreign"),("runAttempt","2"),("diagnosticOnly",False),("ordinaryGateValidated",True),("trancheBAllowed",True),
                ("production",True),("provider",True),("physical",True),("persistentStateExplicitlyCleared",True),("instrumentationTargetSdk",24),
                ("instrumentationManifestVerified",False),("sameOwnedAvdVerified",False),("distinctNonceInvocationsVerified",False),("result","COMPARATIVE_TYPED_COMPLETED")]:
        b=copy.deepcopy(r);b[k]=v;assert classify(b,"0","0")=="HELD"
    for c,rc in [("2","0"),("0","2"),("6","0")]:assert classify(r,c,rc)=="HELD"
def test_probe_budget(S,Monitor,ph):
    F=S["F"];nonce=b"a"*32;target=b"app.hypou.comms.kmp.test"
    assert len(S["PROBE_CHAIN"])==len(set(S["PROBE_CHAIN"]))==12
    assert len(S["TYPED_PROBE_PHASES"])==S["TYPED_PROBE_COUNT"]==33 and len(F["TYPED_PHASES"])==21
    observer=Monitor["Observer"](nonce)
    def row(v,kind=b"NONE"):return b"v1:"+nonce+b":"+target+b":"+v.encode("ascii")+b":"+kind
    # Existing capture buffer and host phase cap are not enlarged.
    assert sum(len(row(v))+1 for v in ph)<16384
    for v in ph:assert observer.accept(row(v))
    assert len(observer.events)==33 and observer.errors==[]
    j={"schema":1,"scope":"optional-ordinary-comms-crash-diagnostic","diagnosticOnly":True,"ordinaryGateValidated":False,
        "source":"a"*40,"runId":"1","runAttempt":"1","events":observer.events,"errors":[]}
    assert F["phases"](j,"a"*40,"1")==ph
    assert F["phases"](j,"b"*40,"1")==[]
    j["events"]=observer.events+[dict(observer.events[0],sequence=n) for n in range(34,46)]
    assert F["phases"](j,"a"*40,"1")==[]
    assert not observer.accept(row(S["PROBE_CHAIN"][0])) and observer.errors==["DUPLICATE_PHASE"]
    other=Monitor["Observer"](nonce);assert other.accept(row("READY"))
    assert other.accept(b"v1:"+b"b"*32+b":"+target+b":PRIVATE:NONE") and len(other.events)==1
    assert not other.accept(row("INBOX_LATE_DENY_PRIVATE")) and other.errors==["INVALID_ENUM"]
    exceptions=Monitor["Observer"](nonce);assert exceptions.accept(row("READY"))
    for _ in range(8):assert exceptions.accept(row("EXCEPTION",b"OTHER"))
    assert not exceptions.accept(row("EXCEPTION",b"OTHER")) and exceptions.errors==["EXCESS_EXCEPTION"]
def test_probe_source(S,screen,inbox,runner,monitor):
    import hashlib
    def sha(x):return hashlib.sha256(x.encode("utf-8")).hexdigest()
    import re
    old_subscription="        val id=s.thread;val sub=if(visible && !accessDenied && id!=null)service.subscribe(id){scope.launch{if(current() && visible && engine.snapshot().thread==id)refresh()}} else null"
    new_subscription="        val id=s.thread;val sub=if(visible && !accessDenied && id!=null)service.subscribe(id){scope.launch(Dispatchers.Main){if(current() && visible && engine.snapshot().thread==id)refresh()}} else null"
    assert screen.count("import kotlinx.coroutines.Dispatchers\n")==1 and screen.count(new_subscription)==1
    assert old_subscription not in screen and screen.count("scope.launch(Dispatchers.Main)")==1
    screen=screen.replace("import kotlinx.coroutines.Dispatchers\n","").replace(new_subscription,old_subscription)
    assert sha(screen)=="7ec69b64445a7c07823533341a105f160a7a2b7c2fde7f9195644ffdc6524bd0"
    # V11 changes marker identity only: exact captured old callback, same
    # calls==2/CAS and original single remove; exit requires actual removal.
    assert inbox.count("capturedObsolete.set(obsolete)")==1
    assert inbox.count("capturedObsolete.get()===invalidated && calls.get()==2")==1
    assert inbox.count("signals.any{it===invalidated} && obsoleteSubscriptionRetired.compareAndSet(false,true)")==1
    assert inbox.count("val removed=signals.remove(invalidated)")==1
    assert inbox.count("if(observe && removed && signals.none{it===invalidated})")==1
    assert "subscriptionCount" not in inbox and "firstSubscriptionRetired" not in inbox
    assert inbox.count("        val capturedObsolete=java.util.concurrent.atomic.AtomicReference<(() -> Unit)?>(null)\n        val obsoleteSubscriptionRetired=java.util.concurrent.atomic.AtomicBoolean(false)")==1
    inbox=inbox.replace("        val capturedObsolete=java.util.concurrent.atomic.AtomicReference<(() -> Unit)?>(null)\n        val obsoleteSubscriptionRetired=java.util.concurrent.atomic.AtomicBoolean(false)","        val subscriptionCount=AtomicInteger()\n        val firstSubscriptionRetired=java.util.concurrent.atomic.AtomicBoolean(false)")
    assert inbox.count("                signals.add(invalidated);return CommsSubscription {\n                    val observe=capturedObsolete.get()===invalidated && calls.get()==2 &&\n                        signals.any{it===invalidated} && obsoleteSubscriptionRetired.compareAndSet(false,true)\n                    if(observe)HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_ENTER)\n                    val removed=signals.remove(invalidated)\n                    if(observe && removed && signals.none{it===invalidated})HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_EXIT)\n                }")==1
    inbox=inbox.replace("                signals.add(invalidated);return CommsSubscription {\n                    val observe=capturedObsolete.get()===invalidated && calls.get()==2 &&\n                        signals.any{it===invalidated} && obsoleteSubscriptionRetired.compareAndSet(false,true)\n                    if(observe)HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_ENTER)\n                    val removed=signals.remove(invalidated)\n                    if(observe && removed && signals.none{it===invalidated})HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_EXIT)\n                }","                val first=subscriptionCount.incrementAndGet()==1\n                signals.add(invalidated);return CommsSubscription {\n                    val observe=first && calls.get()==2 && firstSubscriptionRetired.compareAndSet(false,true)\n                    if(observe)HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_ENTER)\n                    signals.remove(invalidated)\n                    if(observe)HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_FIRST_SUB_CANCEL_EXIT)\n                }")
    assert inbox.count("        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_CALL_ENTER)\n        capturedObsolete.set(obsolete)\n        obsolete()")==1
    inbox=inbox.replace("        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_CALL_ENTER)\n        capturedObsolete.set(obsolete)\n        obsolete()","        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_OBSOLETE_CALL_ENTER)\n        obsolete()")
    assert sha(inbox)=="d501947e8f05e03c32938208673feb7df6d24146cc3c4ed5bd6cd82ef26196d4"
    boundaries=re.findall(r"HypouCommsCrashDiagnostic\.preMountBoundary\(HypouCommsCrashDiagnostic\.PreMountBoundary\.([A-Z_]+)\)",inbox)
    assert boundaries==["ALLOCATED","BASELINE_READY","SERVICE_READY","TYPED_READY","TYPED_MOUNT_ENTER","TYPED_BODY_ENTER","LEGACY_MOUNT_ENTER","LEGACY_BODY_ENTER"]
    inbox=re.sub(r"(?m)^ +HypouCommsCrashDiagnostic\.preMountBoundary\(HypouCommsCrashDiagnostic\.PreMountBoundary\.[A-Z_]+\)\n","",inbox)
    inbox=re.sub(r"HypouCommsCrashDiagnostic\.preMountBoundary\(HypouCommsCrashDiagnostic\.PreMountBoundary\.[A-Z_]+\); ","",inbox)
    expected_sites=[
        ("DENIAL_WAIT","        waitText(\"Sem acesso. Toque para tentar novamente.\")"),
        ("DENIAL_MAIN_THREAD","        assertFalse(nonMainRead.get())"),
        ("RETIRE_WAIT","        ui.waitUntil(6_000){signals.isEmpty()}"),
        ("RECEIPT_RELEASE","        ui.runOnIdle { oldReceipt.complete(Unit) }"),
        ("RECEIPT_WAIT","        ui.waitUntil(6_000){completed.get()}"),
        ("RECEIPT_IDLE","        ui.waitForIdle()"),
        ("RECEIPT_DENIAL_VISIBLE","        ui.onNodeWithText(\"Sem acesso. Toque para tentar novamente.\").assertExists()"),
        ("RECEIPT_OLD_ABSENT","        ui.onNodeWithText(\"Mensagem 1\").assertDoesNotExist()"),
        ("RETRY_CLICK","        ui.onNodeWithText(\"Sem acesso. Toque para tentar novamente.\").performClick()"),
        ("RETRY_VISIBLE","        waitText(\"Mensagem 3\")"),
        ("RETRY_SUBSCRIPTION","        ui.waitUntil(6_000){signals.size==1}"),
        ("OBSOLETE_IGNORED","        ui.waitForIdle();requireOffMain();obsolete();ui.waitForIdle();assertEquals(3,calls.get())"),
        ("CURRENT_SIGNAL","        ui.waitForIdle();requireOffMain();signals.single()();waitText(\"Mensagem 4\")"),
        ("FINAL_IDLE","        ui.waitForIdle()"),
        ("FINAL_VISIBLE","        ui.onNodeWithText(\"Mensagem 4\").assertIsDisplayed()"),
        ("FINAL_DENIAL_ABSENT","        ui.onNodeWithText(\"Sem acesso. Toque para tentar novamente.\").assertDoesNotExist()"),
        ("FINAL_COUNTS","        assertEquals(4,calls.get());assertEquals(1,signals.size);assertFalse(nonMainRead.get())")
    ]
    site_pattern=r"(?m)^        HypouCommsCrashDiagnostic\.beginAssertionSite\(HypouCommsCrashDiagnostic\.AssertionSite\.([A-Z_]+)\)\n([^\n]+)\n        HypouCommsCrashDiagnostic\.endAssertionSite\(HypouCommsCrashDiagnostic\.AssertionSite\.\1\)\n"
    assert re.findall(site_pattern,inbox)==expected_sites
    inbox=re.sub(site_pattern,lambda match:match[2]+"\n",inbox)
    assert sha(inbox)=="ac5e924ddc7ebb214bed4773887fa10cf1452f3bd95461f0eb5a808134c10968"
    a=inbox.index("        if(HypouCommsCrashDiagnostic.typedDifferentialEnabled()){")
    b=inbox.index("        HypouCommsCrashDiagnostic.phase(HypouCommsCrashDiagnostic.Phase.INBOX_LATE_MOUNTED)",a)
    assert sha(inbox[:a])=="62c1de1cb596df9c95383e04f7bf8c37fb31931d802fea09c44f21f4fdc9c9f7"
    assert sha(inbox[b:])=="3a01ade1ddd90c635b99feff10b5c3d20b029104090ae89df6452e611e5224e8"
    assert inbox.count("AndroidDiagnosticDenialProbe")==1 and "override fun denialPhase(stage:AndroidDiagnosticDenialStage)" in inbox[a:b]
    for marker in S["PROBE_CHAIN"]:
        stage=marker.removeprefix("INBOX_LATE_DENY_")
        assert inbox[a:b].count("AndroidDiagnosticDenialStage."+stage+"->HypouCommsCrashDiagnostic.Phase."+marker)==1
        assert runner.count(marker)==1 and monitor.count('b"'+marker+'"')==1
        assert screen.count("probe?.denialPhase(AndroidDiagnosticDenialStage."+stage+")")==1
    assert 'if(!durableText && textGateway==null && service is AndroidDiagnosticMessageSource)' in screen
    assert 'forgetPrivateUi(probe:AndroidDiagnosticDenialProbe?)' in screen and 'denyCurrentRead(probe:AndroidDiagnosticDenialProbe?)' in screen
    assert '(service as? CommsReadDenialDiagnostic)?.readDenialCaught()\n            denyCurrentRead(null)' in screen
    assert screen.count("service as? AndroidDiagnosticDenialProbe")==1
    assert 'probe?.denialPhase(AndroidDiagnosticDenialStage.CALLER_ENTRY)\n                            denyCurrentRead(probe);return' in screen
    assert 'requireOffMain' in inbox[:a] and 'throw denial' in inbox[:a]
    # Exact inverse of V9's only codegen differential: two local defaults
    # removed, four legacy callsites made explicit null; typed probe untouched.
    assert screen.count("forgetPrivateUi(null)")==2 and screen.count("denyCurrentRead(null)")==2
    assert screen.count("forgetPrivateUi(probe);accessDenied=true")==1 and screen.count("denyCurrentRead(probe);return")==1
    assert "forgetPrivateUi()" not in screen and "denyCurrentRead()" not in screen
    restored=screen.replace("fun forgetPrivateUi(probe:AndroidDiagnosticDenialProbe?)","fun forgetPrivateUi(probe:AndroidDiagnosticDenialProbe?=null)").replace("suspend fun denyCurrentRead(probe:AndroidDiagnosticDenialProbe?)","suspend fun denyCurrentRead(probe:AndroidDiagnosticDenialProbe?=null)").replace("forgetPrivateUi(null)","forgetPrivateUi()").replace("denyCurrentRead(null)","denyCurrentRead()")
    assert sha(restored)=="bca750c464082d6a0ba69132307a64f88975788ea8ada243b8a5cedbd133565e"
def test_manifest35(S):
    raw=b'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="app.hypou.comms.kmp.test"><uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35"/><instrumentation android:name="app.hypou.comms.HypouOwnedCommsTestRunner" android:targetPackage="app.hypou.comms.kmp.test"/></manifest>'
    assert S["manifest35_ok"](raw)
    for bad in (raw.replace(b'targetSdkVersion="35"',b'targetSdkVersion="24"'),raw.replace(b'targetSdkVersion="35"',b'targetSdkVersion="36"'),
        raw.replace(b' android:targetSdkVersion="35"',b''),raw.replace(b'minSdkVersion="24"',b'minSdkVersion="25"'),
        raw.replace(b'package="app.hypou.comms.kmp.test"',b'package="foreign"'),
        raw.replace(b'targetPackage="app.hypou.comms.kmp.test"',b'targetPackage="foreign"'),
        raw.replace(b'HypouOwnedCommsTestRunner',b'ForeignRunner'),
        raw.replace(b'<instrumentation',b'<uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35"/><instrumentation'),
        raw[:-1],b"",None):
        assert not S["manifest35_ok"](bad)
    assert S["F"]["manifest_ok"](raw.replace(b'targetSdkVersion="35"',b'targetSdkVersion="24"'))
def test_pre_mount_listener(S,Monitor,runner):
    C=S["listener_pre_mount"];F=S["F"]
    def check(j,source,run,am,detail,mode="LEGACY"):return C(j,source,run,am,detail,mode)
    source="a"*40;run="1";nonce=b"b"*32;target=b"app.hypou.comms.kmp.test"
    def bound(events,errors=None):
        return {"schema":1,"scope":"optional-ordinary-comms-crash-diagnostic","diagnosticOnly":True,"ordinaryGateValidated":False,
                "source":source,"runId":run,"runAttempt":"1","events":events,"errors":[] if errors is None else errors}
    def event(i,p,c="NONE"):
        return {"sequence":i,"phase":p,"category":c,"monotonicNs":i}
    prefix=[event(1,"READY"),event(2,"INBOX_LATE_START")]
    am=b"AM_HELD\n";detail="UNEXPECTED_FAILURE_STATUS"
    assert S["PRE_MOUNT_FAILURES"]==frozenset(x.decode("ascii") for x in Monitor["PRE_MOUNT_FAILURES"])
    assert check(bound(prefix),source,run,am,detail)==("NONE","NONE",[])
    for mode,allowed in [("LEGACY",S["PRE_MOUNT_LEGACY"]),("TYPED",S["PRE_MOUNT_TYPED"])]:
        for kind in S["PRE_MOUNT_FAILURES"]:
            for stage in allowed:
                j=bound(prefix+[event(3,"PRE_MOUNT_FAILURE",kind+"__"+stage)])
                assert check(j,source,run,am,detail,mode)==(kind,stage,F["PHASE_PREFIX"][:2])
                assert F["phases"](j,source,run)==[]
                assert S["case_outcome"]("TYPED",b"AM_EXACT_ONE_PASS\n",F["PHASE_PREFIX"][:2],"EXIT_SELF")!="TYPED_EXACT_ONE_COMPLETED"
    assert S["PRE_MOUNT_LEGACY"]|S["PRE_MOUNT_TYPED"]==frozenset(x.decode("ascii") for x in Monitor["PRE_MOUNT_BOUNDARIES"])
    good=bound(prefix+[event(3,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY")])
    assert check(good,source,run,am,"UNEXPECTED_FAILURE_STACK_ASSERTION")==("ASSERTION","START_ONLY",F["PHASE_PREFIX"][:2])
    assert check(good,source,run,am,"UNEXPECTED_FAILURE_STACK_COMPOSE_TIMEOUT")==("HELD_LISTENER_AM_UNBOUND","NONE",[])
    for a,d in [(b"AM_EXACT_ONE_PASS\n","NONE"),(am,"UNEXPECTED_ERROR_STATUS"),(am,"PIPE"),(am,"UNEXPECTED_CRASH_CANCELED")]:
        assert check(good,source,run,a,d)==("HELD_LISTENER_AM_UNBOUND","NONE",[])
    for stage,mode in [("TYPED_READY","LEGACY"),("TYPED_BODY_ENTER","LEGACY"),("LEGACY_MOUNT_ENTER","TYPED"),("LEGACY_BODY_ENTER","TYPED"),("START_ONLY","FOREIGN")]:
        j=bound(prefix+[event(3,"PRE_MOUNT_FAILURE","VERIFY_ERROR__"+stage)])
        assert check(j,source,run,am,detail,mode)==("HELD_LISTENER_UNBOUND","NONE",[])
    bads=[]
    for k,v in [("source","b"*40),("runId","2"),("runAttempt","2"),("scope","foreign"),("diagnosticOnly",False),("ordinaryGateValidated",True),("errors",["INVALID_ENUM"])]:
        j=copy.deepcopy(good);j[k]=v;bads.append(j)
    for es in [
        [event(1,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","PRIVATE")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","VERIFY_ERROR")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","LINKAGE_FAMILY__START_ONLY")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","VERIFY_ERROR__PRIVATE")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","VERIFY_ERROR__START_ONLY__EXTRA")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY"),event(4,"PRE_MOUNT_FAILURE","OTHER__START_ONLY")],
        prefix+[event(3,"INBOX_LATE_MOUNTED"),event(4,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY")],
        prefix+[event(3,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY"),event(4,"INBOX_LATE_MOUNTED")],
        [event(1,"READY"),event(2,"RESTORED_START"),event(3,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY")],
        [event(1,"READY"),event(2,"EXCEPTION","ASSERTION"),event(3,"PRE_MOUNT_FAILURE","ASSERTION__START_ONLY")],
    ]:bads.append(bound(es))
    for k,v in [("sequence",True),("sequence",2),("monotonicNs",True),("monotonicNs",1),("raw","private")]:
        j=copy.deepcopy(good);j["events"][2][k]=v;bads.append(j)
    for j in bads:assert check(j,source,run,am,detail)==("HELD_LISTENER_UNBOUND","NONE",[])
    def row(p,c=b"NONE",n=nonce,t=target):return b"v1:"+n+b":"+t+b":"+p+b":"+c
    def pre():
        o=Monitor["Observer"](nonce)
        assert o.accept(row(b"READY")) and o.accept(row(b"INBOX_LATE_START"))
        return o
    for k in Monitor["PRE_MOUNT_ENVELOPES"]:
        o=pre();assert o.accept(row(b"PRE_MOUNT_FAILURE",k)) and len(o.events)==3 and not o.errors
        assert not o.accept(row(b"PRE_MOUNT_FAILURE",k))
    o=pre();assert o.accept(row(b"PRE_MOUNT_FAILURE",b"ASSERTION__START_ONLY",n=b"c"*32)) and len(o.events)==2
    for finish in [row(b"PRE_MOUNT_FAILURE",b"PRIVATE"),row(b"PRE_MOUNT_FAILURE",b"ASSERTION__START_ONLY",t=b"app.hypou.comms.kmp")]:
        o=pre();assert not o.accept(finish)
    o=Monitor["Observer"](nonce);assert o.accept(row(b"READY"));assert not o.accept(row(b"PRE_MOUNT_FAILURE",b"ASSERTION__START_ONLY"))
    o=pre();assert o.accept(row(b"INBOX_LATE_MOUNTED"));assert not o.accept(row(b"PRE_MOUNT_FAILURE",b"ASSERTION__START_ONLY"))
    o=pre();assert o.accept(row(b"EXCEPTION",b"ASSERTION"));assert not o.accept(row(b"PRE_MOUNT_FAILURE",b"ASSERTION__START_ONLY"))
    o=pre();assert o.accept(row(b"PRE_MOUNT_FAILURE",b"ASSERTION__START_ONLY"));assert not o.accept(row(b"INBOX_LATE_MOUNTED"))
    # Exact source-only listener gate and no raw/exception mutation: JUnit
    # runtime remains an Android build/run gate, not claimed by these fixtures.
    assert 'class HypouOwnedCommsPreMountListener:RunListener()' in runner
    assert 'args?.getString("hypouOwnedCommsPreMountDiagnostic")==nonce' in runner
    assert 'args?.getString("listener")=="app.hypou.comms.HypouOwnedCommsPreMountListener"' in runner
    assert 'Phase.INBOX_LATE_START->{if(!listenerStage.compareAndSet(0,1))listenerStage.set(3)}' in runner
    assert 'Phase.INBOX_LATE_MOUNTED->{if(!listenerStage.compareAndSet(1,2))listenerStage.set(3)}' in runner
    body=runner.split('class HypouOwnedCommsPreMountListener:RunListener()',1)[1]
    for token in ("description.className==","description.methodName==","starts!=1","finishes!=1","result.runCount!=1","result.ignoreCount!=0","result.assumptionFailureCount!=0","result.failureCount==1","result.failureCount>=2","reported=true","preMountKind(failure.exception)"):
        assert token in body
    assert all(token not in body for token in (".message",".stackTrace",".getTrace(",".cause","throw failure","result.failures","System.exit","Log."))
    assert "preMountBoundarySnapshot()!=fixedBoundary" in body and "assertionSiteSnapshot()!=fixedSite" in body and "failures>0 && (boundary!=stage || site!=currentSite)" in body
    assert 'is LinkageError->PreMountKind.LINKAGE_OTHER' in runner
    for java,kind in [("NoClassDefFoundError","NO_CLASS_DEF"),("NoSuchMethodError","NO_SUCH_METHOD"),("NoSuchFieldError","NO_SUCH_FIELD"),
            ("VerifyError","VERIFY_ERROR"),("IllegalAccessError","ILLEGAL_ACCESS_ERROR"),("AbstractMethodError","ABSTRACT_METHOD_ERROR"),
            ("IncompatibleClassChangeError","INCOMPATIBLE_CLASS_CHANGE"),("ExceptionInInitializerError","INITIALIZER_ERROR"),
            ("BootstrapMethodError","BOOTSTRAP_METHOD_ERROR"),("ClassCircularityError","CLASS_CIRCULARITY"),("ClassFormatError","CLASS_FORMAT_ERROR"),
            ("UnsupportedClassVersionError","UNSUPPORTED_CLASS_VERSION"),("UnsatisfiedLinkError","UNSATISFIED_LINK")]:
        assert '"java.lang.'+java+'"->PreMountKind.'+kind in runner
    assert 'mountBoundary.compareAndSet(previous.ordinal,boundary.ordinal)' in runner
    assert 'if(!preMountEligible())return' in runner
    assert 'PreMountBoundary.TYPED_READY->if(typed)PreMountBoundary.SERVICE_READY else null' in runner
    assert 'PreMountBoundary.LEGACY_MOUNT_ENTER->if(!typed)PreMountBoundary.SERVICE_READY else null' in runner
    assert 'PreMountBoundary.TYPED_MOUNT_ENTER->if(typed)PreMountBoundary.TYPED_READY else null' in runner
    assert 'PreMountBoundary.LEGACY_BODY_ENTER->if(!typed)PreMountBoundary.LEGACY_MOUNT_ENTER else null' in runner
    assert 'PreMountBoundary.TYPED_BODY_ENTER->if(typed)PreMountBoundary.TYPED_MOUNT_ENTER else null' in runner
    assert S["blank"]("LEGACY")["listenerFailureStage"]=="NONE"
def test_post_mount_listener(S,Monitor,runner):
    source="a"*40;run="1";nonce=b"b"*32;target=b"app.hypou.comms.kmp.test"
    F=S["F"];C=S["listener_post_mount"];am=b"AM_HELD\n";detail="UNEXPECTED_FAILURE_STATUS"
    def event(i,p,c="NONE"):return {"sequence":i,"phase":p,"category":c,"monotonicNs":i}
    def bound(events,errors=None):
        return {"schema":1,"scope":"optional-ordinary-comms-crash-diagnostic","diagnosticOnly":True,"ordinaryGateValidated":False,
            "source":source,"runId":run,"runAttempt":"1","events":events,"errors":[] if errors is None else errors}
    def envelope(ph,kind="ASSERTION",site="DENIAL_WAIT"):
        return bound([event(i,p) for i,p in enumerate(ph,1)]+[event(len(ph)+1,"POST_MOUNT_FAILURE",kind+"__"+site)])
    chain=S["POST_TEST_CHAIN"]
    typed_deny=("INBOX_LATE_SECOND_READ_DENIAL","INBOX_LATE_TYPED_DENIAL_RETURNED")+S["PROBE_CHAIN"]
    legacy_deny=("INBOX_LATE_SECOND_READ_DENIAL","INBOX_LATE_DENIAL_CONSTRUCTED","INBOX_LATE_DENIAL_CAUGHT")
    assert set(S["POST_SITE_PHASE"])=={v.decode("ascii") for v in Monitor["POST_MOUNT_SITES"]}
    for mode,deny in [("TYPED",typed_deny),("LEGACY",legacy_deny)]:
        for site,(before,after) in S["POST_SITE_PHASE"].items():
            t=chain.index(before)
            ph=list(chain[:7])+list(deny)+list(chain[7:t+1])
            assert after not in ph
            for kind in S["PRE_MOUNT_FAILURES"]:
                j=envelope(ph,kind,site)
                assert C(j,source,run,am,detail,mode)==(kind,site,ph)
                assert F["phases"](j,source,run)==[]
                assert S["case_outcome"]("TYPED",b"AM_EXACT_ONE_PASS\n",ph,"EXIT_SELF")!="TYPED_EXACT_ONE_COMPLETED"
    ph=list(chain[:8]);good=envelope(ph)
    assert C(good,source,run,am,"UNEXPECTED_FAILURE_STACK_ASSERTION","LEGACY")==("ASSERTION","DENIAL_WAIT",ph)
    assert C(good,source,run,am,"UNEXPECTED_FAILURE_STACK_COMPOSE_TIMEOUT","LEGACY")==("HELD_LISTENER_AM_UNBOUND","NONE",[])
    for a,d in [(b"AM_EXACT_ONE_PASS\n","NONE"),(am,"UNEXPECTED_ERROR_STATUS"),(am,"UNEXPECTED_CRASH_CANCELED")]:
        assert C(good,source,run,a,d,"LEGACY")==("HELD_LISTENER_AM_UNBOUND","NONE",[])
    bads=[envelope(ph,site="PRIVATE"),envelope(ph,site="RETRY_CLICK"),envelope(ph[:-1]),envelope(ph+[chain[8]]),
           envelope(ph[:7]+[typed_deny[1],chain[7]]),envelope(ph[:7]+[F["TYPED_CANCEL"][1],chain[7]]),
           envelope(ph[:7]+[chain[7],chain[9]]),envelope(ph[:7]+[chain[7],chain[7]]),envelope(ph[:7]+[chain[7],"RESTORED_START"])]
    for k,v in [("source","b"*40),("runId","2"),("runAttempt","2"),("scope","foreign"),("ordinaryGateValidated",True),("errors",["INVALID_ENUM"])]:
        j=copy.deepcopy(good);j[k]=v;bads.append(j)
    for k,v in [("sequence",True),("monotonicNs",1),("category","ASSERTION"),("category","ASSERTION__DENIAL_WAIT__EXTRA"),("private","raw")]:
        j=copy.deepcopy(good);j["events"][-1][k]=v;bads.append(j)
    for extra in [event(len(ph)+2,"POST_MOUNT_FAILURE","ASSERTION__DENIAL_WAIT"),event(len(ph)+2,chain[8])]:
        j=copy.deepcopy(good);j["events"].append(extra);bads.append(j)
    for j in bads:assert C(j,source,run,am,detail,"TYPED")==("HELD_LISTENER_UNBOUND","NONE",[])
    assert C(bound([event(i,p) for i,p in enumerate(ph,1)]),source,run,am,detail,"LEGACY")==("NONE","NONE",[])
    def row(p,c=b"NONE",n=nonce,t=target):return b"v1:"+n+b":"+t+b":"+p+b":"+c
    def pre():
        o=Monitor["Observer"](nonce)
        for p in ph:assert o.accept(row(p.encode("ascii")))
        return o
    for kindsite in Monitor["POST_MOUNT_ENVELOPES"]:
        o=pre();assert o.accept(row(b"POST_MOUNT_FAILURE",kindsite)) and len(o.events)==len(ph)+1 and not o.errors
        assert not o.accept(row(b"POST_MOUNT_FAILURE",kindsite))
    o=pre();assert not o.accept(row(b"POST_MOUNT_FAILURE",b"ASSERTION__PRIVATE"))
    o=pre();assert o.accept(row(b"POST_MOUNT_FAILURE",b"ASSERTION__DENIAL_WAIT",n=b"c"*32)) and len(o.events)==len(ph)
    o=Monitor["Observer"](nonce);assert o.accept(row(b"READY"));assert not o.accept(row(b"POST_MOUNT_FAILURE",b"ASSERTION__DENIAL_WAIT"))
    o=pre();assert o.accept(row(b"EXCEPTION",b"ASSERTION"));assert not o.accept(row(b"POST_MOUNT_FAILURE",b"ASSERTION__DENIAL_WAIT"))
    o=pre();assert o.accept(row(b"POST_MOUNT_FAILURE",b"ASSERTION__DENIAL_WAIT"));assert not o.accept(row(b"INBOX_LATE_DENIAL_VISIBLE"))
    assert 'assertionSite.compareAndSet(0,site.ordinal+1)' in runner and 'assertionSite.compareAndSet(site.ordinal+1,0)' in runner
    assert 'if(!postMountEligible())return' in runner and 'listenerStage.get()==2' in runner
    assert 'emit("POST_MOUNT_FAILURE",kind.name+"__"+site.name)' in runner
    assert 'else if(fixedSite!=null)HypouCommsCrashDiagnostic.recordAssertionSiteFailure(fixed,fixedSite)' in runner
def exercise(S,e,i,boot,P,E,Monitor,screen,inbox,runner,monitor):
    test_manifest35(S)
    test_probe_source(S,screen,inbox,runner,monitor)
    test_pid_monitor(P,E,S)
    test_stock_termination(P,E,S)
    test_am_rejections(S)
    test_pre_mount_listener(S,Monitor,runner)
    test_post_mount_listener(S,Monitor,runner)
    test_cleanup(S);test_cleanup_poll(S)
    test_boot_pid(boot)
    bad=boot.replace(' --observe "${args[@]}"', ' --observe "$adb_bin" "$ANDROID_SERIAL" "$pid" "$" "$generation"')
    assert bad!=boot
    try:test_boot_pid(bad)
    except subprocess.CalledProcessError:pass
    else:raise AssertionError("numeric shell PID binding not enforced")
    assert S["history_ok"](e,i)
    for k in ("schema","prior","current","phaseProjection","raw"):
        b=copy.deepcopy(e);del b[k];assert not S["history_ok"](b,i)
    for k,v in [("schema",True),("schema",2),("phaseProjection",e["phaseProjection"][:-1]),("phaseProjection",e["phaseProjection"]+["INBOX_LATE_DENIAL_CAUGHT"])]:
        b=copy.deepcopy(e);b[k]=v;assert not S["history_ok"](b,i)
    for section in ("prior","current"):
        for k in e[section]:
            b=copy.deepcopy(e);b[section][k]="wrong";assert not S["history_ok"](b,i)
    for idx in range(4):
        b=copy.deepcopy(e);b["raw"][idx]+=" ";assert not S["history_ok"](b,i)
        b=copy.deepcopy(e);b["raw"][idx]={};assert not S["history_ok"](b,i)
    b=copy.deepcopy(i);b["feature-comms"]=b["feature-comms"][:-1];assert not S["history_ok"](e,b)
    l=S["test_script"]("LEGACY","a"*32);t=S["test_script"]("TYPED","b"*32)
    assert "-e hypouOwnedCommsTypedDiagnostic" not in l
    assert t.count("-e hypouOwnedCommsTypedDiagnostic '"+("b"*32)+"'")==1
    assert l.count("-e hypouOwnedCommsDiagnostic '"+("a"*32)+"'")==1
    anchor=" -e hypouOwnedCommsExitDiagnostic 1"
    base=S["F"]["TEST_GUEST"].replace(anchor," -e hypouOwnedCommsPreMountDiagnostic '__NONCE__' -e listener app.hypou.comms.HypouOwnedCommsPreMountListener"+anchor)
    assert l==S["typed_am_script"](base.replace(" -e hypouOwnedCommsTypedDiagnostic '__NONCE__'","")).replace("__NONCE__","a"*32)
    assert t==S["typed_am_script"](base).replace("__NONCE__","b"*32)
    for script,nonce in ((l,"a"*32),(t,"b"*32)):
        assert script.count("-e listener app.hypou.comms.HypouOwnedCommsPreMountListener")==1
        assert script.count("-e hypouOwnedCommsPreMountDiagnostic '"+nonce+"'")==1
        assert "newRunListenerMode" not in script
    for m,n in [("legacy","a"*32),("TYPED","a"*31),("TYPED","A"*32),("OTHER","a"*32)]:
        try:S["test_script"](m,n)
        except ValueError:pass
        else:raise AssertionError("mode")
    F=S["F"];C=S["case_outcome"];before=F["PHASE_AFTER_CONSTRUCTION"]
    assert C("LEGACY",b"AM_HELD\n",before,"NATIVE_CRASH")=="LEGACY_NATIVE_EXACT"
    for am,ph,ex in [(b"AM_EXACT_ONE_PASS\n",before,"NATIVE_CRASH"),(b"AM_HELD\n",before,"HELD"),(b"AM_HELD\n",before[:-1],"NATIVE_CRASH"),(b"AM_HELD\n",before+["INBOX_LATE_DENIAL_CAUGHT"],"NATIVE_CRASH")]:
        assert C("LEGACY",am,ph,ex)!="LEGACY_NATIVE_EXACT"
    # One valid extension of the exact existing fixed typed DAG.
    ph=list(F["TYPED_CHAIN"]);ph.insert(ph.index("INBOX_LATE_SECOND_READ_DENIAL"),F["TYPED_RETURN"])
    at=ph.index("INBOX_LATE_SUB_RETIRED");ph[at:at]=F["TYPED_CANCEL"]
    assert F["typed_body"](ph)
    prior_ph=ph.copy()
    assert C("TYPED",b"AM_EXACT_ONE_PASS\n",prior_ph,"EXIT_SELF")=="HELD_INCOMPLETE"
    at=ph.index("INBOX_LATE_TYPED_DENIAL_RETURNED")+1;ph[at:at]=S["PROBE_CHAIN"]
    assert len(ph)==33 and F["typed_body"]([x for x in ph if x in F["TYPED_PHASES"]])
    test_probe_budget(S,Monitor,ph)
    assert C("TYPED",b"AM_EXACT_ONE_PASS\n",ph,"EXIT_SELF")=="TYPED_EXACT_ONE_COMPLETED"
    for am,ex in [(b"AM_HELD\n","EXIT_SELF"),(b"AM_EXACT_ONE_PASS\n","HELD"),(b"AM_EXACT_ONE_PASS\n","NATIVE_CRASH"),(b"AM_EXACT_ONE_PASS\n","OTHER_FIXED_EXIT")]:
        assert C("TYPED",am,ph,ex)!="TYPED_EXACT_ONE_COMPLETED"
    for k in range(len(ph)):
        assert C("TYPED",b"AM_EXACT_ONE_PASS\n",ph[:k]+ph[k+1:],"EXIT_SELF")!="TYPED_EXACT_ONE_COMPLETED"
    legacy=S["blank"]("LEGACY");typed=S["blank"]("TYPED")
    for x in (legacy,typed):
        x.update(am="HELD",preAbsent=True,freshBound=True,postAbsent=True,postApk="EXACT",ownerVerified=True)
    legacy.update(outcome="LEGACY_NATIVE_EXACT",exit="NATIVE_CRASH",processGenerationProof="VERIFIED");typed.update(outcome="TYPED_EXACT_ONE_COMPLETED",am="EXACT_ONE_PASS",exit="EXIT_SELF",processGenerationProof="VERIFIED")
    assert S["final_result"](legacy,typed)=="COMPARATIVE_TYPED_COMPLETED"
    for k,v in [("am","EXACT_ONE_PASS"),("exit","HELD"),("processGenerationProof","HELD")]:
        b=legacy.copy();b[k]=v;assert not S["can_compare"](b) and S["final_result"](b,typed)=="HELD_TYPED_NOT_EXECUTED"
    for k,v in [("am","HELD"),("exit","HELD"),("processGenerationProof","HELD")]:
        b=typed.copy();b[k]=v;assert S["final_result"](legacy,b)=="TYPED_NOT_COMPLETED"
    assert S["typed_phase_summary"](ph)==(33,"INBOX_LATE_FINAL_VISIBLE","NONE")
    assert all(S["phase_presence"](ph).values())
    missing=[x for x in ph if x!="INBOX_LATE_TYPED_DENIAL_RETURNED"]
    assert not S["phase_presence"](missing)["typedDenialReturnedObserved"] and S["phase_presence"](missing)["secondReadDenialObserved"]
    assert not any(S["phase_presence"](ph[:2]+["PRIVATE"]).values())
    assert S["typed_phase_summary"](ph[:-1])==(32,ph[-2],"PHASE_COUNT")
    assert S["typed_phase_summary"](ph[:2])==(2,"INBOX_LATE_START","PHASE_PRE_MOUNT")
    assert S["legacy_phase_summary"](ph[:2])==(2,"INBOX_LATE_START","PHASE_PRE_MOUNT")
    assert S["legacy_phase_summary"](before)==(len(before),"INBOX_LATE_DENIAL_CONSTRUCTED","PHASE_LEGACY_OBSERVED")
    assert S["legacy_phase_summary"](ph)==(0,"NONE","PHASE_RECEIPT_UNBOUND")
    assert S["legacy_phase_summary"]([])==(0,"NONE","PHASE_RECEIPT_UNBOUND")
    assert C("LEGACY",b"AM_HELD\n",ph[:2],"OTHER_FIXED_EXIT")=="LEGACY_NOT_EXACT_OR_HELD"
    assert C("TYPED",b"AM_HELD\n",ph[:2],"OTHER_FIXED_EXIT")=="HELD_INCOMPLETE"
    assert S["typed_phase_summary"](ph[:2]+["PRIVATE_TEXT"])==(0,"NONE","PHASE_RECEIPT_UNBOUND")
    assert S["typed_phase_summary"]([])==(0,"NONE","PHASE_RECEIPT_UNBOUND")
    malformed=ph.copy();malformed[2],malformed[3]=malformed[3],malformed[2]
    assert S["typed_phase_summary"](malformed)[2]=="PHASE_CHAIN_ORDER"
    malformed=ph.copy();malformed.remove(F["TYPED_RETURN"]);malformed.insert(malformed.index("INBOX_LATE_SUB_RETIRED"),F["TYPED_RETURN"])
    assert S["typed_phase_summary"](malformed)[2]=="PHASE_CALLBACK_ORDER"
    malformed=ph.copy();q,r=map(malformed.index,F["TYPED_CANCEL"]);malformed[q],malformed[r]=malformed[r],malformed[q]
    assert S["typed_phase_summary"](malformed)[2]=="PHASE_CANCEL_ORDER"
    malformed=ph.copy();q,r=map(malformed.index,S["PROBE_CHAIN"][:2]);malformed[q],malformed[r]=malformed[r],malformed[q]
    assert S["typed_phase_summary"](malformed)[2]=="PHASE_DENY_PROBE_ORDER"
    malformed=ph.copy()
    for x in F["TYPED_CANCEL"]:malformed.remove(x)
    k=malformed.index("INBOX_LATE_DENY_EPOCH_ADVANCED");malformed[k:k]=F["TYPED_CANCEL"]
    assert S["typed_phase_summary"](malformed)[2]=="PHASE_PROBE_CANCEL_ORDER"
    x=json.loads(e["raw"][3]);assert S["exit_rejection"](x,e["current"]["source"],e["current"]["run"])=="HELD_PID_POLL_AMBIGUOUS"
    x["reason"]="PRIVATE";assert S["exit_rejection"](x,e["current"]["source"],e["current"]["run"])=="EXIT_RECEIPT_HELD"
    x["reason"]="USER_REQUESTED";assert F["exit_category"](x,e["current"]["source"],e["current"]["run"])=="OTHER_FIXED_EXIT"
    assert S["observed_exit_reason"](x,e["current"]["source"],e["current"]["run"])=="USER_REQUESTED"
    assert S["observed_exit_reason"](x,"wrong",e["current"]["run"])=="NONE"
    x["reason"]="PRIVATE";assert S["observed_exit_reason"](x,e["current"]["source"],e["current"]["run"])=="NONE"
    for k in ("preAbsent","freshBound","postAbsent","ownerVerified"):
        b=legacy.copy();b[k]=False;assert not S["can_try_typed"](b) and S["final_result"](b,typed)=="HELD_TYPED_NOT_EXECUTED"
        b=typed.copy();b[k]=False;assert S["final_result"](legacy,b)=="TYPED_NOT_COMPLETED"
    b=legacy.copy();b["postApk"]="HELD";assert not S["can_try_typed"](b)
    b=legacy.copy();b["am"]="NOT_OBSERVED";assert not S["can_try_typed"](b)
    b=legacy.copy();b["outcome"]="LEGACY_NOT_EXACT_OR_HELD";assert S["can_try_typed"](b) and S["final_result"](b,typed)=="EXPLORATORY_TYPED_COMPLETED"
    b=typed.copy();b["postApk"]="ABSENT";assert S["final_result"](legacy,b)=="TYPED_NOT_COMPLETED"
    b=typed.copy();b["outcome"]="TYPED_BODY_COMPLETE_EXIT_HELD";assert S["final_result"](legacy,b)=="TYPED_NOT_COMPLETED"
    calls=[]
    def runner(m,n):
        calls.append((m,n));return legacy if m=="LEGACY" else typed
    n1,n2="a"*32,"b"*32
    assert S["run_pair"](n1,n2,runner,lambda:True)==(legacy,typed,True)
    assert calls==[("LEGACY",n1),("TYPED",n2)]
    calls.clear();a,b,distinct=S["run_pair"](n1,n2,runner,lambda:False)
    assert a==legacy and b["outcome"]=="NOT_EXECUTED" and distinct and calls==[("LEGACY",n1)]
    calls.clear();a,b,distinct=S["run_pair"](n1,n1,runner,lambda:True)
    assert not distinct and a["outcome"]==b["outcome"]=="NOT_EXECUTED" and not calls
    calls.clear();a,b,distinct=S["run_pair"](n1,"bad",runner,lambda:True)
    assert not distinct and not calls
    calls.clear()
    def held_runner(m,n):
        calls.append((m,n));v=legacy.copy();v["postAbsent"]=False;return v
    a,b,distinct=S["run_pair"](n1,n2,held_runner,lambda:True)
    assert distinct and b["outcome"]=="NOT_EXECUTED" and calls==[("LEGACY",n1)]
    # Fail before local APK, guest operations, or report creation when source,
    # history, ordinary OFF proof, or owner prerequisite is false.
    g=S["observe"].__globals__;original={k:g[k] for k in ("source_run","verify_history","compile_off_ok","owner","local_apk","exact_absent","adb_fixed")}
    def forbidden(*a,**kw):raise AssertionError("early operation")
    try:
        g["source_run"]=lambda:("a"*40,"1")
        g["local_apk"]=forbidden;g["adb_fixed"]=forbidden
        for missing in ("verify_history","compile_off_ok","owner"):
            for k in ("verify_history","compile_off_ok","owner"):g[k]=(lambda *a:True)
            g[missing]=(lambda *a:False)
            assert S["observe"](("none",)*5)==2
        g["owner"]=lambda a:False;g["exact_absent"]=forbidden
        assert not S["ensure_apk"](("none",)*5,None,"ignored")
        assert S["cleanup"](("none",)*5)==2
    finally:g.update(original)
    return "PASS historical exact hashes, source/mode, DAG/matrix, exploratory isolation, no early writes"
if __name__=="__main__":
    p=Path("qa/android/comms-diagnostic/standalone")
    s=runpy.run_path(str(p/"standalone.py"))
    e=json.loads((p/"historical-evidence.json").read_text(encoding="utf-8"))
    i=json.loads(Path("qa/android/expected-instrumentation.json").read_text(encoding="utf-8"))
    feature=Path("feature-comms/src")
    kt=feature/"androidMain/kotlin/app/hypou/comms/CommsScreen.kt"
    it=feature/"androidInstrumentedTest/kotlin/app/hypou/comms"
    m=p.parent/"monitor.py"
    print(exercise(s,e,i,(p/"boot.sh").read_text(encoding="utf-8"),runpy.run_path(str(p/"pid-detail-monitor.py")),runpy.run_path(str(p.parent/"exit-monitor.py")),runpy.run_path(str(m)),
                   kt.read_text(encoding="utf-8"),(it/"AndroidInboxProof.kt").read_text(encoding="utf-8"),(it/"HypouOwnedCommsTestRunner.kt").read_text(encoding="utf-8"),m.read_text(encoding="utf-8")))
