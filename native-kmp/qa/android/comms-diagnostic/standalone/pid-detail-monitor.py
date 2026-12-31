"""Standalone-only fixed PID rejection labels; original monitor remains immutable."""
import runpy
from pathlib import Path

ROOT=Path("qa/android/comms-diagnostic")
PID_REJECTIONS=frozenset("CAP MULTI_CANONICAL STATUS_MISMATCH EMPTY_STATUS MISSING_LF SCALAR_FORMAT LINE_SHAPE".split())
PREFIXES=("HELD_PID_INITIAL_AMBIGUOUS","HELD_PID_POLL_AMBIGUOUS")
def patch_guest(s):
    old='    [ "$(printf \'%s\' "$raw" | wc -c)" -le 32 ] || return 2\n'
    new='    [ "$(printf \'%s\' "$raw" | wc -c)" -le 32 ] || { printf \'CAP\\n\'; return 2; }\n'
    # The exact preexisting get_pid function is the only 32-byte parser
    # with this AWK scalar pattern; date has a separate identical cap.
    start=s.index("get_pid() {");end=s.index("get_date() {",start);pid=s[start:end]
    replacements=(
      (old,new),
      ("      NR==1 && /^[1-9][0-9]{0,8}$/ {pid=$0;next}","      NR==1 {first=$0}\n      NR==2 {second=$0}\n      NR==1 && /^[1-9][0-9]{0,8}$/ {pid=$0;next}"),
      ('      END {if (!bad && NR==1 && empty) exit 1; if (bad || NR!=2 || !ok || pid=="") exit 2; print pid}',
       '''      END {
          if (!bad && NR==1 && empty) exit 1
          if (bad || NR!=2 || !ok || pid=="") {
              if(NR==2 && second=="|0" && first ~ /^[1-9][0-9]{0,8}( [1-9][0-9]{0,8})+$/) print "MULTI_CANONICAL"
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
    case "$2" in CAP|MULTI_CANONICAL|STATUS_MISMATCH|EMPTY_STATUS|MISSING_LF|SCALAR_FORMAT|LINE_SHAPE) emit "$1"_"$2";; *) emit "$1";; esac
}
'''
    if s.count(anchor)!=1:raise ValueError("PID diagnostic helper anchor")
    s=s.replace(anchor,helper+anchor)
    for a,b in (('*) emit HELD_PID_INITIAL_AMBIGUOUS;;','*) emit_pid_ambiguity HELD_PID_INITIAL_AMBIGUOUS "$current";;'),
                ('else emit HELD_PID_POLL_AMBIGUOUS','else emit_pid_ambiguity HELD_PID_POLL_AMBIGUOUS "$current"')):
        if s.count(a)!=1:raise ValueError("PID diagnostic emit anchor")
        s=s.replace(a,b)
    return s
def run():
    module=runpy.run_path(str(ROOT/"exit-monitor.py"))
    shared=module["guest_script"].__globals__
    shared["GUEST"]=patch_guest(shared["GUEST"])
    shared["VALUES"]=shared["VALUES"] | frozenset(p+"_"+r for p in PREFIXES for r in PID_REJECTIONS)
    return module["main"]()
if __name__=="__main__":
    raise SystemExit(run())
