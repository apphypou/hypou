"""Pure source fixtures; no emulator, ADB, provider, SQL, network or writes."""
import copy,json,runpy,sys,subprocess
from pathlib import Path
def test_boot_pid(boot):
    def one(prefix):
        rows=[x for x in boot.splitlines() if x.startswith(prefix)]
        assert len(rows)==1
        return rows[0]
    selected=[one('generation="$(python3 '),one('[[ "$generation" =~ '),one('args=('),
              one('strict_stop() '),one('python3 -I -B qa/android/comms-diagnostic/standalone/standalone.py --observe '),
              one('python3 -I -B qa/android/comms-diagnostic/standalone/standalone.py --cleanup ')]
    assert selected[0].endswith(' --bind "$pid" "$$")" || exit 2')
    assert selected[2]=='args=("$adb_bin" "$ANDROID_SERIAL" "$pid" "$$" "$generation")'
    assert boot.count('"$$"')==2
    stub=r"""
set -euo pipefail
[[ "$$" =~ ^[1-9][0-9]*$ ]]
pid=65432; adb_bin=/sdk/adb; ANDROID_SERIAL=emulator-5556
observe_rc=0; cleanup_rc=0; observed=0; cleaned=0
python3() {
  [[ "$1" == -I && "$2" == -B ]] || return 99
  case "$4" in
    --bind)
      [[ "$#" == 6 && "$3" == qa/android/comms-diagnostic/fresh-process.py && "$5" == "$pid" && "$6" == "$$" ]] || return 99
      printf '56789\n';;
    --observe|--cleanup)
      [[ "$#" == 9 && "$3" == qa/android/comms-diagnostic/standalone/standalone.py &&
         "$5" == "$adb_bin" && "$6" == "$ANDROID_SERIAL" && "$7" == "$pid" && "$8" == "$$" && "$9" == "$generation" ]] || return 99
      if [[ "$4" == --observe ]]; then observed=1; else cleaned=1; fi;;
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
    subprocess.run(["bash","-c",stub+"\n"+"\n".join(selected)+"\n"+verify],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
def exercise(S,e,i,boot):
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
    assert t.replace("b"*32,"a"*32).replace(" -e hypouOwnedCommsTypedDiagnostic '"+("a"*32)+"'","")==l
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
    assert C("TYPED",b"AM_EXACT_ONE_PASS\n",ph,"EXIT_SELF")=="TYPED_EXACT_ONE_COMPLETED"
    for am,ex in [(b"AM_HELD\n","EXIT_SELF"),(b"AM_EXACT_ONE_PASS\n","HELD"),(b"AM_EXACT_ONE_PASS\n","NATIVE_CRASH"),(b"AM_EXACT_ONE_PASS\n","OTHER_FIXED_EXIT")]:
        assert C("TYPED",am,ph,ex)!="TYPED_EXACT_ONE_COMPLETED"
    for k in range(len(ph)):
        assert C("TYPED",b"AM_EXACT_ONE_PASS\n",ph[:k]+ph[k+1:],"EXIT_SELF")!="TYPED_EXACT_ONE_COMPLETED"
    legacy=S["blank"]("LEGACY");typed=S["blank"]("TYPED")
    for x in (legacy,typed):
        x.update(am="HELD",preAbsent=True,freshBound=True,postAbsent=True,postApk="EXACT",ownerVerified=True)
    legacy["outcome"]="LEGACY_NATIVE_EXACT";typed["outcome"]="TYPED_EXACT_ONE_COMPLETED";typed["am"]="EXACT_ONE_PASS"
    assert S["final_result"](legacy,typed)=="COMPARATIVE_TYPED_COMPLETED"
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
    print(exercise(s,e,i,(p/"boot.sh").read_text(encoding="utf-8")))
