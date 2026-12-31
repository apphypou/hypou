"""Standalone-only fixed PID rejection labels; original monitor remains immutable."""
import json, os, re, runpy, sys
from pathlib import Path

ROOT=Path("qa/android/comms-diagnostic")
PID_REJECTIONS=frozenset("CAP MULTI_CANONICAL MULTI_EMITTER_PRESENT MULTI_EMITTER_ABSENT MULTI_EMITTER_AMBIGUOUS STATUS_MISMATCH EMPTY_STATUS MISSING_LF SCALAR_FORMAT LINE_SHAPE".split())
PREFIXES=("HELD_PID_INITIAL_AMBIGUOUS","HELD_PID_POLL_AMBIGUOUS")
def patch_guest(s):
    old='    [ "$(printf \'%s\' "$raw" | wc -c)" -le 32 ] || return 2\n'
    new='    [ "$(printf \'%s\' "$raw" | wc -c)" -le 32 ] || { printf \'CAP\\n\'; return 2; }\n'
    # The exact preexisting get_pid function is the only 32-byte parser
    # with this AWK scalar pattern; date has a separate identical cap.
    start=s.index("get_pid() {");end=s.index("get_date() {",start);pid=s[start:end]
    replacements=(
      (old,new),
      ('printf \'%s\' "$raw" | awk \'', 'printf \'%s\' "$raw" | awk -v emitter="$pid" \''),
      ("      NR==1 && /^[1-9][0-9]{0,8}$/ {pid=$0;next}","      NR==1 {first=$0}\n      NR==2 {second=$0}\n      NR==1 && /^[1-9][0-9]{0,8}$/ {pid=$0;next}"),
      ('      END {if (!bad && NR==1 && empty) exit 1; if (bad || NR!=2 || !ok || pid=="") exit 2; print pid}',
       '''      END {
          if (!bad && NR==1 && empty) exit 1
          if (bad || NR!=2 || !ok || pid=="") {
              if(NR==2 && second=="|0" && first ~ /^[1-9][0-9]{0,8}( [1-9][0-9]{0,8})+$/) {
                  # Membership only in the already bounded old held sample.
                  # No candidate chosen, no PID/start/owner/command proof added.
                  if(emitter !~ /^[1-9][0-9]{0,8}$/) print "MULTI_CANONICAL"
                  else {
                      n=split(first,candidates," ")
                      for(i=1;i<=n;i++) {
                          key="P" candidates[i]
                          if(++seen[key]>1)dup=1
                          if(key==("P" emitter))hits++
                      }
                      if(dup || hits>1)print "MULTI_EMITTER_AMBIGUOUS"
                      else if(hits==1)print "MULTI_EMITTER_PRESENT"
                      else print "MULTI_EMITTER_ABSENT"
                  }
              }
              else if(NR==2 && first ~ /^[1-9][0-9]{0,8}$/ && second ~ /^\\|[0-9]+$/) print "STATUS_MISMATCH"
              else if(NR==1 && first ~ /^\\|[0-9]+$/) print "EMPTY_STATUS"
              else if(NR==1 && first ~ /^[1-9][0-9]{0,8}\\|[0-9]+$/) print "MISSING_LF"
              else if(NR==2 && second=="|0") print "SCALAR_FORMAT"
              else print "LINE_SHAPE"
              exit 2
          }
          print pid
      }''')
    )
    for a,b in replacements:
        if pid.count(a)!=1:raise ValueError("PID diagnostic anchor")
        pid=pid.replace(a,b)
    s=s[:start]+pid+s[end:]
    anchor="get_date() {"
    helper='''emit_pid_ambiguity() {
    case "$2" in CAP|MULTI_CANONICAL|MULTI_EMITTER_PRESENT|MULTI_EMITTER_ABSENT|MULTI_EMITTER_AMBIGUOUS|STATUS_MISMATCH|EMPTY_STATUS|MISSING_LF|SCALAR_FORMAT|LINE_SHAPE) emit "$1"_"$2";; *) emit "$1";; esac
}
'''
    if s.count(anchor)!=1:raise ValueError("PID diagnostic helper anchor")
    s=s.replace(anchor,helper+anchor)
    for a,b in (('*) emit HELD_PID_INITIAL_AMBIGUOUS;;','*) emit_pid_ambiguity HELD_PID_INITIAL_AMBIGUOUS "$current";;'),
                ('else emit HELD_PID_POLL_AMBIGUOUS','else emit_pid_ambiguity HELD_PID_POLL_AMBIGUOUS "$current"')):
        if s.count(a)!=1:raise ValueError("PID diagnostic emit anchor")
        s=s.replace(a,b)
    return s
def patch_stock_guest(s):
    # Same existing 65537-byte matched exit-info capture; fixed optional
    # stock description only. No raw details or extra query/permission.
    replacements=(
        ('if (exact_process && valid_reason) {matches++; answer=value[reason]; answer_stamp=stamp}',
         'if (exact_process && valid_reason) {matches++; answer=value[reason]; answer_stamp=stamp; answer_stock=(reason==10 && force_stop && details==1 && stock_detail && pkg=="app.hypou.comms.kmp.test")}'),
        ('match_pid=0; time_in_range=0; exact_process=0; valid_reason=0; next',
         'match_pid=0; time_in_range=0; exact_process=0; valid_reason=0; details=0; stock_detail=0; force_stop=0; next'),
        ('if (index(line,"(" label[reason] ") subreason=")==1 && line ~ / status=-?[0-9]+$/) valid_reason=1',
         'if (index(line,"(" label[reason] ") subreason=")==1 && line ~ / status=-?[0-9]+$/) valid_reason=1\n        force_stop=(reason==10 && line ~ /^\\(USER REQUESTED\\) subreason=21 \\(FORCE STOP\\) status=-?[0-9]+$/)'),
        ('    END {\n        finish_record()',
         '''    /importance=|description=/ {
        # Only the matching record can carry the optional fixed stock detail.
        # An absent/duplicate/malformed detail leaves old EXIT unchanged.
        if (record) {
            details++
            if (times==1 && processes==1 && $0 ~ /^          importance=[0-9]+ pss=[0-9]+(\\.[0-9]{1,2})?(KB|MB|GB|TB|PB)? rss=[0-9]+(\\.[0-9]{1,2})?(KB|MB|GB|TB|PB)? description=stop app[.]hypou[.]comms[.]kmp[.]test due to finished inst state=empty trace=null$/) stock_detail=1
        }
        next
    }
    END {
        finish_record()'''),
        ('if (answer=="CRASH_NATIVE") print answer "|" answer_stamp\n            else print answer',
         'if (answer=="CRASH_NATIVE") print answer "|" answer_stamp\n            else if (answer=="USER_REQUESTED" && answer_stock) print "USER_REQUESTED|FINISHED_INSTRUMENTATION"\n            else print answer'),
        ('      HELD_NO_MATCH) [ "$retry" = 3 ]',
         '''      USER_REQUESTED\\|FINISHED_INSTRUMENTATION)
          confirm_gone || emit HELD_RECHECK
          printf 'EXIT=USER_REQUESTED\\nSTOCK=FINISHED_INSTRUMENTATION\\n'
          exit 0;;
      HELD_NO_MATCH) [ "$retry" = 3 ]''')
    )
    for a,b in replacements:
        if s.count(a)!=1:raise ValueError("Stock diagnostic anchor")
        s=s.replace(a,b)
    return s
def classify_stock(payload,original):
    if payload==b"EXIT=USER_REQUESTED\nSTOCK=FINISHED_INSTRUMENTATION\n":
        return original(b"EXIT=USER_REQUESTED\n"),"FINISHED_INSTRUMENTATION"
    return original(payload),"NONE"
def write_stock_detail(out):
    # Original main validates the path and writes the independent exit
    # receipt first. A detail may never overwrite it or create other output.
    if out.name!="comms-exit-observations.json" or out.is_symlink() or not out.is_file() or out.stat().st_size>200000 or out.parent.is_symlink():return
    j=json.loads(out.read_text(encoding="utf-8"))
    source=os.environ.get("GITHUB_SHA","");run=os.environ.get("GITHUB_RUN_ID","")
    if not re.fullmatch(r"[0-9a-f]{40}",source) or not re.fullmatch(r"[1-9][0-9]{0,20}",run) or os.environ.get("GITHUB_RUN_ATTEMPT")!="1":return
    if j!={"schema":1,"scope":"optional-ordinary-comms-guest-exit-reason","diagnosticOnly":True,"ordinaryGateValidated":False,
           "source":source,"runId":run,"runAttempt":"1","reason":"USER_REQUESTED"} or type(j.get("schema")) is not int or j.get("diagnosticOnly") is not True or j.get("ordinaryGateValidated") is not False:return
    detail=out.with_name("comms-stock-observations.json")
    with detail.open("x",encoding="utf-8") as f:
        json.dump({"schema":1,"scope":"optional-standalone-comms-stock-termination","diagnosticOnly":True,"ordinaryGateValidated":False,
                   "source":source,"runId":run,"runAttempt":"1","exitReason":"USER_REQUESTED","stockCategory":"FINISHED_INSTRUMENTATION"},f,separators=(",",":"));f.write("\n")
def run():
    module=runpy.run_path(str(ROOT/"exit-monitor.py"))
    shared=module["guest_script"].__globals__
    shared["GUEST"]=patch_stock_guest(patch_guest(shared["GUEST"]))
    shared["VALUES"]=shared["VALUES"] | frozenset(p+"_"+r for p in PREFIXES for r in PID_REJECTIONS)
    original=shared["classify_observations"]
    detail="NONE"
    def classify(payload):
        nonlocal detail
        result,detail=classify_stock(payload,original)
        return result
    shared["classify_observations"]=classify
    try:
        rc=module["main"]()
        if rc==0 and detail=="FINISHED_INSTRUMENTATION" and len(sys.argv)==4:
            try:write_stock_detail(Path(sys.argv[3]))
            except (OSError,ValueError,TypeError):pass
        return rc
    finally:shared["classify_observations"]=original
if __name__=="__main__":
    raise SystemExit(run())
