"""Optional exact-run full original Comms34 JUnit listener with two probe sequences from the owned API35 AVD.

Only the dedicated listener's nonce-bound, fixed-enum INFO tag is read.
No raw log lines, package names, nonce, exception messages or stack traces
are persisted; the observer can never validate or alter the ordinary gate.
"""
import json, os, re, selectors, signal, subprocess, sys, time
from pathlib import Path

TARGET=b"app.hypou.comms.kmp.test"
FAILURES={b"NO_THROWABLE",b"COMPOSE_TIMEOUT",b"ASSERTION",b"CANCELLATION",
    b"VERIFY_ERROR",b"NO_SUCH_METHOD_ERROR",b"NO_CLASS_DEF_ERROR",
    b"INCOMPATIBLE_CLASS_CHANGE_ERROR",b"OTHER_LINKAGE",b"ILLEGAL_STATE",
    b"ILLEGAL_ARGUMENT",b"NULL_POINTER",b"SECURITY",b"OUT_OF_MEMORY",b"RUNTIME_EXACT",b"RUNTIME_OTHER_SUBTYPE",b"COMPOSE_CASCADE_HEADER",b"ANDROID_COMPOSE_TIMEOUT",b"COMPOSE_NOT_IDLE",b"PIXEL_COPY",b"ESPRESSO_PERFORM",b"ESPRESSO_NO_VIEW",b"ESPRESSO_AMBIGUOUS_VIEW",b"ESPRESSO_NOT_IDLE",b"ESPRESSO_NO_ROOT",b"ESPRESSO_IDLING_TIMEOUT",b"ERROR",b"OTHER"}

IDS={1:frozenset(["Q001","Q002","Q003","Q004","Q005","Q006","Q007","Q008","Q009","Q010","Q011","Q012","Q013","Q014","Q015","Q016","Q017","Q018","Q019","Q020","Q021","Q022","Q023","Q024","Q025","Q026","Q027","Q028","Q029","Q030","Q031","Q032","Q033","Q034"])}
STAGES={"Q019":["NH_RIG_READY","NH_MOUNT_RETURNED","NH_HYPE_VISIBLE","NH_OPEN_TAP_RETURNED","NH_FAILED_NOTICE_VISIBLE","NH_RETRY_TAP_RETURNED","NH_SECOND_PATCH_OBSERVED","NH_IDLE","NH_FINAL_ASSERTED"],"Q025":["RD_RIG_READY","RD_MOUNT_RETURNED","RD_READY_VISIBLE","RD_INITIAL_IDLE","RD_COUNTS_CAPTURED","RD_SCROLL_0","RD_BUBBLE_0","RD_SCROLL_1","RD_BUBBLE_1","RD_SCROLL_2","RD_BUBBLE_2","RD_SCROLL_3","RD_BUBBLE_3","RD_TARGET_SCROLL","RD_RECEIPT_ASSERTED","RD_DELETED_HIDDEN","RD_FINAL_IDLE","RD_COUNTS_ASSERTED","RD_NO_SEND_ASSERTED"]}
MAX_EVENTS=2+3*len(IDS[1])+sum(len(x) for x in STAGES.values())

class Observer:
    def __init__(self,nonce,chunk):
        if not re.fullmatch(rb"[0-9a-f]{32}",nonce) or chunk not in IDS:raise ValueError("Invalid diagnostic identity")
        self.prefix=b"v1:"+nonce+b":"
        self.target=None
        self.expected=IDS[chunk]
        self.events=[]
        self.errors=[]
        self.state="NEW"
        self.active=None
        self.results={}
        self.stages={k:[] for k in self.expected if k in STAGES}
        self.fault=None

    def hold(self,code):
        self.errors.append(code)
        return False

    def accept(self,row):
        if not row.startswith(self.prefix):return True
        fields=row[len(self.prefix):].split(b":")
        if len(fields)!=4 or fields[0]!=TARGET:return self.hold("INVALID_BOUND_MARKER")
        _,phase,category,rawid=fields
        try:case=rawid.decode("ascii")
        except UnicodeError:return self.hold("INVALID_BOUND_MARKER")
        if len(self.events)>=MAX_EVENTS:return self.hold("EXCESS_MARKERS")
        if phase==b"READY" and category==b"NONE" and case=="NONE" and self.state=="NEW":
            self.target=TARGET;self.state="READY"
        elif phase==b"TEST_STARTED" and category==b"NONE" and self.state=="READY" and case in self.expected and case not in self.results:
            self.active=case;self.fault=None;self.state="STARTED"
        elif phase==b"STAGE" and self.state=="STARTED" and case==self.active:
            if case not in STAGES:return self.hold("INVALID_STAGE_CASE")
            plan=STAGES[case];done=self.stages[case]
            if len(done)>=len(plan) or category!=plan[len(done)].encode("ascii"):return self.hold("INVALID_STAGE_ORDER")
            done.append(plan[len(done)])
        elif phase==b"TEST_FAILURE" and category in FAILURES and self.state=="STARTED" and case==self.active:
            self.fault=category.decode("ascii");self.state="FAULT"
        elif phase==b"ASSUMPTION" and category==b"NONE" and self.state=="STARTED" and case==self.active:
            self.fault="ASSUMPTION";self.state="FAULT"
        elif phase==b"IGNORED" and category==b"NONE" and self.state=="READY" and case in self.expected and case not in self.results:
            self.results[case]="IGNORED"
        elif phase==b"TEST_FINISHED" and category==b"NONE" and self.state in ("STARTED","FAULT") and case==self.active:
            self.results[case]=self.fault or "PASSED";self.active=None;self.fault=None;self.state="READY"
        elif phase==b"RUN_EXACT_CLASS_PASS" and category==b"NONE" and case=="NONE" and self.state=="READY" and set(self.results)==self.expected and set(self.results.values())=={"PASSED"}:
            self.state="TERMINAL_PASS"
        elif phase==b"RUN_EXACT_CLASS_FAIL" and category==b"NONE" and case=="NONE" and self.state=="READY" and set(self.results)==self.expected and set(self.results.values())<=({"PASSED"}|{x.decode("ascii") for x in FAILURES}) and set(self.results.values())!={"PASSED"}:
            self.state="TERMINAL_FAIL"
        elif phase==b"RUN_OTHER_HELD" and category==b"NONE" and case=="NONE" and self.state in ("READY","STARTED","FAULT"):
            self.state="TERMINAL_HELD"
        else:return self.hold("INVALID_TRANSITION")
        self.events.append({"sequence":len(self.events)+1,"phase":phase.decode("ascii"),"category":category.decode("ascii"),"caseId":case})
        return True

def main():
    adb, serial, out, chunk_arg = sys.argv[1:]
    if chunk_arg not in ('1',):raise SystemExit('Unexpected chunk')
    chunk_id = int(chunk_arg)
    if serial != "emulator-5556" or not Path(adb).is_absolute():
        raise SystemExit("Unexpected diagnostic transport")
    if any(os.environ.get(k) for k in ("ADB_SERVER_SOCKET", "ANDROID_ADB_SERVER_ADDRESS", "ANDROID_ADB_SERVER_PORT")):
        raise SystemExit("Unexpected diagnostic daemon")
    source = os.environ.get("GITHUB_SHA", "")
    run = os.environ.get("GITHUB_RUN_ID", "")
    attempt = os.environ.get("GITHUB_RUN_ATTEMPT", "")
    if not re.fullmatch(r"[0-9a-f]{40}", source) or not re.fullmatch(r"[1-9][0-9]{0,20}", run) or attempt != "1":
        raise SystemExit("Unexpected diagnostic run identity")
    nonce = os.environ.pop("HYPOU_COMMS_DIAGNOSTIC_NONCE", "").encode("ascii")
    observer = Observer(nonce,chunk_id)
    out = Path(out)
    if out.exists() or out.is_symlink() or not out.parent.is_dir() or out.parent.is_symlink():
        raise SystemExit("Unexpected diagnostic path")
    stopped = None
    def halt(signum, frame):
        nonlocal stopped
        if stopped is None:
            # Allow already-buffered matching events up to 750ms to drain.
            stopped = time.monotonic() + .75
    signal.signal(signal.SIGTERM, halt)
    signal.signal(signal.SIGINT, halt)
    try:
        with subprocess.Popen([adb, "-s", serial, "logcat", "-b", "main", "-T", "1", "-v", "raw",
                               "HypouCommsCohortStageDiag:I", "*:S"], stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL) as p:
            try:
                with selectors.DefaultSelector() as sel:
                    sel.register(p.stdout, selectors.EVENT_READ)
                    pending = b""
                    while stopped is None or time.monotonic() < stopped:
                        if not sel.select(.2):
                            if p.poll() is not None:
                                observer.errors.append("LOGCAT_EXIT")
                                break
                            continue
                        raw_block = os.read(p.stdout.fileno(), 4096)
                        if not raw_block:
                            if stopped is None:
                                observer.errors.append("LOGCAT_EOF")
                            break
                        pending += raw_block
                        if len(pending) > 16384:
                            observer.errors.append("LOGCAT_OVERSIZE")
                            break
                        valid = True
                        while b"\n" in pending:
                            row, pending = pending.split(b"\n", 1)
                            if not observer.accept(row.rstrip(b"\r")):
                                valid = False
                                break
                        if not valid:
                            break
                    if pending.startswith(observer.prefix):
                        observer.errors.append("INCOMPLETE_BOUND_MARKER")
            finally:
                if p.poll() is None:
                    p.terminate()
                    try:
                        p.wait(2)
                    except subprocess.TimeoutExpired:
                        p.kill()
                        p.wait(2)
    except (OSError, subprocess.SubprocessError):
        observer.errors.append("LOGCAT_UNAVAILABLE")
    if observer.target is None:
        observer.errors.append("NO_EXACT_READY")
    result = {"schema": 1, "scope": "optional-comms34-stage-junit-listener",
              "diagnosticOnly": True, "ordinaryGateValidated": False,
              "source": source, "runId": run, "runAttempt": attempt,
              "chunk": chunk_id, "events": observer.events, "errors": observer.errors}
    with out.open("x", encoding="utf-8") as f:
        json.dump(result, f, separators=(",", ":"))
        f.write("\n")
    print("Comms34 stage listener observations:", len(observer.events), "monitor errors:", len(observer.errors))
    return 0 if observer.target is not None and not observer.errors else 1

if __name__ == "__main__":
    raise SystemExit(main())
