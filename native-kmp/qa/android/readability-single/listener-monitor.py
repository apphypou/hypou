"""Optional exact-run single readability JUnit listener from the owned API35 AVD.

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
    b"ILLEGAL_ARGUMENT",b"NULL_POINTER",b"SECURITY",b"OUT_OF_MEMORY",b"RUNTIME",b"ERROR",b"OTHER"}

class Observer:
    def __init__(self,nonce):
        if not re.fullmatch(rb"[0-9a-f]{32}",nonce):raise ValueError("Invalid diagnostic identity")
        self.prefix=b"v1:"+nonce+b":"
        self.target=None
        self.events=[]
        self.errors=[]
        self.state="NEW"
        self.fault=None

    def hold(self,code):
        self.errors.append(code)
        return False

    def accept(self,row):
        if not row.startswith(self.prefix):return True
        fields=row[len(self.prefix):].split(b":")
        if len(fields)!=3 or fields[0]!=TARGET:return self.hold("INVALID_BOUND_MARKER")
        _,phase,category=fields
        if len(self.events)>=5:return self.hold("EXCESS_MARKERS")
        if phase==b"UNEXPECTED_TEST" and category==b"NONE":return self.hold("UNBOUND_CASE")
        if phase==b"UNBOUND_FAILURE" and category in FAILURES:return self.hold("UNBOUND_FAILURE")
        if phase==b"READY" and category==b"NONE" and self.state=="NEW":
            self.target=TARGET;self.state="READY"
        elif phase==b"TEST_STARTED" and category==b"NONE" and self.state=="READY":
            self.state="STARTED"
        elif phase==b"TEST_FAILURE" and category in FAILURES and self.state=="STARTED":
            self.fault="FAILURE";self.state="FAULT"
        elif phase==b"ASSUMPTION" and category==b"NONE" and self.state=="STARTED":
            self.fault="ASSUMPTION";self.state="FAULT"
        elif phase==b"IGNORED" and category==b"NONE" and self.state=="READY":
            self.fault="IGNORED";self.state="IGNORED"
        elif phase==b"TEST_FINISHED" and category==b"NONE" and self.state in ("STARTED","FAULT"):
            self.state="FINISHED"
        elif phase==b"RUN_EXACT_ONE_PASS" and category==b"NONE" and self.state=="FINISHED" and self.fault is None:
            self.state="TERMINAL"
        elif phase==b"RUN_EXACT_ONE_FAIL" and category==b"NONE" and self.state=="FINISHED" and self.fault=="FAILURE":
            self.state="TERMINAL"
        elif phase==b"RUN_OTHER_HELD" and category==b"NONE" and self.state in ("READY","STARTED","FAULT","FINISHED","IGNORED"):
            self.state="TERMINAL"
        else:return self.hold("INVALID_TRANSITION")
        self.events.append({"sequence":len(self.events)+1,"phase":phase.decode("ascii"),"category":category.decode("ascii")})
        return True

def main():
    adb, serial, out = sys.argv[1:]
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
    observer = Observer(nonce)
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
                               "HypouReadabilityDiag:I", "*:S"], stdout=subprocess.PIPE,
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
                        chunk = os.read(p.stdout.fileno(), 4096)
                        if not chunk:
                            if stopped is None:
                                observer.errors.append("LOGCAT_EOF")
                            break
                        pending += chunk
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
    result = {"schema": 1, "scope": "optional-readability-junit-listener",
              "diagnosticOnly": True, "ordinaryGateValidated": False,
              "source": source, "runId": run, "runAttempt": attempt,
              "events": observer.events, "errors": observer.errors}
    with out.open("x", encoding="utf-8") as f:
        json.dump(result, f, separators=(",", ":"))
        f.write("\n")
    print("Readability listener observations:", len(observer.events), "monitor errors:", len(observer.errors))
    return 0 if observer.target is not None and not observer.errors else 1

if __name__ == "__main__":
    raise SystemExit(main())
