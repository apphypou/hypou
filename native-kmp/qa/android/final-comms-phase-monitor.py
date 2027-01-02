"""Optional exact-run synthetic Comms observation from the owned API35 AVD.

Only the dedicated test runner's nonce-bound, fixed-enum INFO tag is read.
No raw log lines, package names, nonce, exception messages or stack traces
are persisted; the observer can never validate or alter the ordinary gate.
"""
import json, os, re, selectors, signal, subprocess, sys, time
from pathlib import Path

TARGETS = {b"app.hypou.comms.kmp", b"app.hypou.comms.kmp.test"}
PHASES = {
    b"RESTORED_START", b"RESTORED_JOURNAL", b"RESTORED_MOUNTED",
    b"RESTORED_CLOSED_VERIFIED", b"RESTORED_CLOSED_RECHECKED",
    b"RESTORED_OPEN_CONFIRMED", b"RESTORED_RETRY_DISPATCH",
    b"RESTORED_EXACT_RECEIPT", b"RESTORED_FINAL_VISIBLE",
    b"TERMS_DENIAL_START", b"TERMS_DENIAL_END",
    b"STATUS_DENIAL_START", b"STATUS_DENIAL_END",
    b"INBOX_LATE_START", b"INBOX_LATE_MOUNTED", b"INBOX_LATE_INITIAL_VISIBLE",
    b"INBOX_LATE_READ_PENDING", b"INBOX_LATE_OBSOLETE_SIGNAL", b"INBOX_LATE_DENIAL_VISIBLE",
    b"INBOX_LATE_SUB_RETIRED", b"INBOX_LATE_RECEIPT_RELEASED", b"INBOX_LATE_RECEIPT_IGNORED",
    b"INBOX_LATE_MANUAL_RETRY", b"INBOX_LATE_REOPENED", b"INBOX_LATE_OBSOLETE_IGNORED",
    b"INBOX_LATE_CURRENT_SIGNAL", b"INBOX_LATE_FINAL_VISIBLE",
    b"INBOX_LATE_OBSOLETE_CALL_ENTER", b"INBOX_LATE_OBSOLETE_CALL_RETURNED",
    b"INBOX_LATE_SECOND_READ_DENIAL", b"INBOX_LATE_DENIAL_CONSTRUCTED", b"INBOX_LATE_DENIAL_CAUGHT", b"INBOX_LATE_TYPED_DENIAL_RETURNED", b"INBOX_LATE_FIRST_SUB_CANCEL_ENTER",
    b"INBOX_LATE_FIRST_SUB_CANCEL_EXIT",
    b"TYPED_HEAD_START",
    b"TYPED_HEAD_MOUNT_RETURNED",
    b"TYPED_HEAD_OLD_IO_ENTERED",
    b"TYPED_HEAD_OLD_IO_RELEASED",
    b"TYPED_HEAD_NEW_IO_ALLOWED",
    b"TYPED_HEAD_OLD_WAIT_RETURNED",
    b"TYPED_HEAD_CALLBACK_READY",
    b"TYPED_HEAD_CALLBACK_RETURNED",
    b"TYPED_HEAD_RETRY_VISIBLE",
    b"TYPED_HEAD_TWO_READS_ASSERTED",
    b"TYPED_HEAD_RELEASE_ENTER",
    b"TYPED_HEAD_RELEASE_RETURNED",
    b"TYPED_HEAD_BOTH_CLOSED",
    b"TYPED_HEAD_IDLE",
    b"TYPED_HEAD_FINAL_ASSERTED",
    b"TYPED_EXCEPTIONAL_FIXTURE",
    b"TYPED_EXCEPTIONAL_MOUNT_RETURNED",
    b"TYPED_EXCEPTIONAL_CLOSED_TRANSIENT",
    b"TYPED_EXCEPTIONAL_IDLE",
    b"TYPED_EXCEPTIONAL_FINAL_ASSERTED",
    b"TYPED_EXCEPTIONAL_THROWN",
    b"TIMELINE_FIXTURE",
    b"TIMELINE_MOUNT",
    b"TIMELINE_INITIAL_VISIBLE",
    b"TIMELINE_OLD_HIDDEN",
    b"TIMELINE_APPEND71",
    b"TIMELINE_NEW71_VISIBLE",
    b"TIMELINE_SCROLL40",
    b"TIMELINE_HISTORY_VISIBLE",
    b"TIMELINE_TAIL71_HIDDEN",
    b"TIMELINE_APPEND72",
    b"TIMELINE_WAIT_IDLE",
    b"TIMELINE_HISTORY_PRESERVED",
    b"TIMELINE_NEW72_HIDDEN",
    b"TIMELINE_SCROLL72",
    b"TIMELINE_NEW72_VISIBLE",
    b"TIMELINE_SCROLL_TAIL",
    b"TIMELINE_APPEND73",
    b"TIMELINE_NEW73_VISIBLE",
    b"TIMELINE_DONE",
    b"TIMELINE_THROWN",
    b"NEW_HYPE_BACK_FIXTURE",
    b"NEW_HYPE_BACK_MOUNT",
    b"NEW_HYPE_BACK_INBOX",
    b"NEW_HYPE_BACK_OPEN",
    b"NEW_HYPE_BACK_ENTERED",
    b"NEW_HYPE_BACK_NAVIGATE",
    b"NEW_HYPE_BACK_RELEASE",
    b"NEW_HYPE_BACK_RETURN_AND_DISCONNECT",
    b"NEW_HYPE_BACK_DISCONNECT_ACK",
    b"NEW_HYPE_BACK_IDLE",
    b"NEW_HYPE_BACK_NO_DISPATCH",
    b"NEW_HYPE_BACK_INBOX_RESTORED",
    b"NEW_HYPE_BACK_DONE",
    b"NEW_HYPE_BACK_THROWN",
}
EXCEPTIONS = {
    b"CHAT_READ_DENIED", b"COMPOSE_TIMEOUT", b"CANCELLATION", b"ASSERTION",
    b"OUT_OF_MEMORY", b"ILLEGAL_STATE", b"ILLEGAL_ARGUMENT", b"NULL_POINTER",
    b"SECURITY", b"LINKAGE", b"RUNTIME", b"ERROR", b"OTHER",
}

class Observer:
    def __init__(self, nonce):
        if not re.fullmatch(rb"[0-9a-f]{32}", nonce):
            raise ValueError("Invalid diagnostic identity")
        self.prefix = b"v1:" + nonce + b":"
        self.target = None
        self.events = []
        self.errors = []
        self.phases = set()
        self.exceptions = 0

    def accept(self, row):
        # Other rows (including replayed tag history) cannot carry this run's
        # identity. A malformed current-run marker is a held observation.
        if not row.startswith(self.prefix):
            return True
        fields = row[len(self.prefix):].split(b":")
        if len(fields) != 3 or fields[0] not in TARGETS:
            self.errors.append("INVALID_BOUND_MARKER")
            return False
        target, phase, category = fields
        if phase == b"READY":
            if self.target is not None or category != b"NONE":
                self.errors.append("INVALID_READY")
                return False
            self.target = target
        elif self.target is None or target != self.target:
            self.errors.append("UNPROVEN_OR_CHANGED_TARGET")
            return False
        elif phase in PHASES and category == b"NONE":
            if phase in self.phases:
                self.errors.append("DUPLICATE_PHASE")
                return False
            self.phases.add(phase)
        elif phase == b"EXCEPTION" and category in EXCEPTIONS:
            if self.exceptions >= 8:
                self.errors.append("EXCESS_EXCEPTION")
                return False
            self.exceptions += 1
        else:
            self.errors.append("INVALID_ENUM")
            return False
        self.events.append({"sequence": len(self.events)+1, "phase": phase.decode("ascii"),
                            "category": category.decode("ascii"), "monotonicNs": time.monotonic_ns()})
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
                               "HypouCommsCrashDiag:I", "*:S"], stdout=subprocess.PIPE,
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
    result = {"schema": 1, "scope": "optional-full-integration-comms-phase-diagnostic",
              "diagnosticOnly": True, "ordinaryGateValidated": False,
              "source": source, "runId": run, "runAttempt": attempt,
              "events": observer.events, "errors": observer.errors}
    with out.open("x", encoding="utf-8") as f:
        json.dump(result, f, separators=(",", ":"))
        f.write("\n")
    print("Comms observations:", len(observer.events), "monitor errors:", len(observer.errors))
    return 0 if observer.target is not None and not observer.errors else 1

if __name__ == "__main__":
    raise SystemExit(main())
