"""HELD source-only host orchestration for the optional offline process-death proof.
No CLI dispatch. Owner must independently review/install exact APKs and run only on a
fresh sole-owned disposable API35 emulator, no provider/backend/route. Caller must
destroy emulator and private app data even after failure or host death; this code never
uses pm clear, uninstall, global adb kill-server, root, network or customer device.
"""
import hashlib
import json
import os
import pathlib
import re
import select
import subprocess as sp
import time

APP="app.hypou.nativepreview"
TEST=APP+".test"
SERIAL="emulator-5556"
RUNNER=TEST+"/androidx.test.runner.AndroidJUnitRunner"
CLASS=APP+".OfflineProcessDeathProof"
SOURCE_SHA="01e3596495740412552837810e1a74c5ff106e4e01f56b8ac2177173a628d30f"
HEX64=re.compile(r"[0-9a-f]{64}")
HEX40=re.compile(r"[0-9a-f]{40}")
NONCE=re.compile(r"[0-9a-f]{32}")
BOOT=re.compile(r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")
class Hold(RuntimeError):pass
def need(ok):
    if not ok:raise Hold("Offline process proof held")

def exact_binding(raw,pin):
    """Previous independently verified official build + fresh emulator-owner receipt.
    Shape and digest validation do not establish provenance; no arbitrary self-asserted
    receipt from the fixture can grant authority. Outer caller verifies actual ownership.
    """
    need(type(raw) is bytes and 0<len(raw)<=4096 and type(pin) is str and HEX64.fullmatch(pin) and
         hashlib.sha256(raw).hexdigest()==pin)
    def unique(pairs):
        d={}
        for k,v in pairs:need(k not in d);d[k]=v
        return d
    try:r=json.loads(raw.decode("utf8"),object_pairs_hook=unique)
    except (ValueError,UnicodeError,RecursionError):raise Hold("Offline process proof held") from None
    need(type(r) is dict and set(r)=={"schema","source","runId","fixtureSourceSha256","appApkSha256",
        "testApkSha256","serial","boot","nonce","api","adbPid","adbStartTicks","hostNetns","ownedFreshEmulator","soleDevice",
        "freshInstall","providerFlagsOff","stagingOff","noInternet","exactBuildVerified"})
    need(r["schema"]=="hypou-offline-process-death-build-v1" and r["fixtureSourceSha256"]==SOURCE_SHA and
         type(r["source"]) is str and HEX40.fullmatch(r["source"]) and
         type(r["runId"]) is str and re.fullmatch(r"[1-9][0-9]{0,20}",r["runId"]) and
         type(r["appApkSha256"]) is str and HEX64.fullmatch(r["appApkSha256"]) and
         type(r["testApkSha256"]) is str and HEX64.fullmatch(r["testApkSha256"]) and
         r["appApkSha256"]!=r["testApkSha256"] and r["serial"]==SERIAL and
         type(r["boot"]) is str and BOOT.fullmatch(r["boot"]) and
         type(r["nonce"]) is str and NONCE.fullmatch(r["nonce"]) and
         type(r["api"]) is int and r["api"]==35 and type(r["adbPid"]) is int and r["adbPid"]>1 and
         type(r["adbStartTicks"]) is int and r["adbStartTicks"]>0 and
         type(r["hostNetns"]) is str and re.fullmatch(r"net:\[\d+\]",r["hostNetns"]))
    for k in ("ownedFreshEmulator","soleDevice","freshInstall","providerFlagsOff","stagingOff","noInternet","exactBuildVerified"):
        need(r[k] is True)
    return r

def read_bounded(p,deadline,limit):
    data=bytearray();fd=p.stdout.fileno()
    while time.monotonic()<deadline:
        if not select.select([fd],[],[],min(.2,max(0,deadline-time.monotonic())))[0]:continue
        chunk=os.read(fd,min(4096,limit+1-len(data)))
        if not chunk:return bytes(data)
        data.extend(chunk);need(len(data)<=limit)
    raise Hold("Offline process output timeout")
def stop_child(p):
    if p.poll() is None:
        p.terminate()
        try:p.wait(timeout=3)
        except sp.TimeoutExpired:p.kill();p.wait(timeout=3)
    if p.stdout is not None:p.stdout.close()

class OwnedDevice:
    def __init__(self,adb,env,b):
        self.adb=pathlib.Path(adb).resolve(strict=True);self.env=dict(env);self.b=b
        need(os.geteuid()!=0 and self.adb.name=="adb" and self.adb.is_file() and os.access(self.adb,os.X_OK))
        # Local ephemeral server only; explicit caller owns daemon/emulator.
        need(set(self.env)=={"PATH","LC_ALL","HOME","USER","LOGNAME","ANDROID_HOME","ANDROID_SDK_ROOT",
            "ANDROID_AVD_HOME","ANDROID_USER_HOME","JAVA_HOME","ADB_MDNS_AUTO_CONNECT"} and
            self.env.get("ADB_MDNS_AUTO_CONNECT")=="")
        self.uid=None;self.test_uid=None
        self.check_device()
        self.uid=self.package_uid(APP)
        self.test_uid=self.package_uid(TEST);need(self.test_uid!=self.uid)
        self.check_install(APP,b["appApkSha256"]);self.check_install(TEST,b["testApkSha256"])
        self.absent()
    def check_daemon(self):
        # Exact local daemon from independent owned-run observation; adb client
        # may auto-start a replacement if its server dies, reject identity drift.
        pid=self.b["adbPid"];p=pathlib.Path("/proc",str(pid))
        need(p.stat().st_uid==os.geteuid() and (p/"exe").resolve(strict=True)==self.adb and
             os.readlink(p/"ns/net")==os.readlink("/proc/self/ns/net")==self.b["hostNetns"])
        raw=(p/"stat").read_text();need(len(raw)<=8192)
        m=re.fullmatch(r"([0-9]+) \((.*)\) ([^\n]+)\n?",raw)
        need(m and int(m[1])==pid)
        fields=m[3].split();need(len(fields)>19 and fields[0] not in ("Z","X","x") and
              fields[19].isdecimal() and int(fields[19])==self.b["adbStartTicks"])
        child=sp.Popen(["/usr/bin/ss","-H","-lntp"],env=self.env,stdin=sp.DEVNULL,stdout=sp.PIPE,stderr=sp.DEVNULL)
        try:
            dl=time.monotonic()+5;rows=read_bounded(child,dl,65536).decode("utf8").splitlines()
            child.wait(timeout=max(.01,dl-time.monotonic()));need(child.returncode==0)
            hits=[]
            for row in rows:
                cols=row.split();need(len(cols)>=5)
                if cols[3].endswith(":5037"):
                    need(cols[3]=="127.0.0.1:5037" and re.findall(r"pid=(\d+)",row)==[str(pid)])
                    hits.append(row)
            need(len(hits)==1)
        finally:stop_child(child)
    def popen(self,*args):
        self.check_daemon()
        return sp.Popen([str(self.adb),"-H","127.0.0.1","-P","5037",*args],env=self.env,stdin=sp.DEVNULL,stdout=sp.PIPE,stderr=sp.DEVNULL)
    def call(self,*args,timeout=12,limit=65536):
        p=self.popen(*args);deadline=time.monotonic()+timeout
        try:
            raw=read_bounded(p,deadline,limit);p.wait(timeout=max(.01,deadline-time.monotonic()))
            need(p.returncode==0 and time.monotonic()<=deadline)
            self.check_daemon();return raw.decode("utf8").strip()
        finally:stop_child(p)
    def get(self,*args,timeout=12):
        return self.call("-s",SERIAL,*args,timeout=timeout)
    def check_device(self):
        need(self.call("devices").splitlines()==["List of devices attached",SERIAL+"\tdevice"])
        need(self.get("shell","getprop","ro.build.version.sdk")=="35" and
             self.get("shell","getprop","ro.kernel.qemu")=="1" and
             self.get("shell","cat","/proc/sys/kernel/random/boot_id")==self.b["boot"])
        need(self.get("shell","settings","get","global","airplane_mode_on")=="1" and
             self.get("shell","settings","get","global","wifi_on")=="0" and
             self.get("shell","settings","get","global","mobile_data")=="0" and
             self.get("reverse","--list")=="")
        # Caller independently fences network and owns server/emulator; these
        # checks reject drift, not proof of absolute network isolation.
        if self.uid is not None:need(self.package_uid(APP)==self.uid)
        if self.test_uid is not None:need(self.package_uid(TEST)==self.test_uid)
    def check_both_installed(self):
        self.check_device()
        self.check_install(APP,self.b["appApkSha256"]);self.check_install(TEST,self.b["testApkSha256"])
    def package_uid(self,pkg):
        need(pkg in (APP,TEST))
        rows=self.get("shell","cmd","package","list","packages","-U","--user","0",pkg).splitlines()
        hits=[re.fullmatch(r"package:"+re.escape(pkg)+r" uid:([0-9]{5})",s) for s in rows]
        hits=[m for m in hits if m];need(len(hits)==1)
        value=int(hits[0][1]);need(10000<=value<100000)
        return value
    def check_install(self,pkg,expected):
        raw=self.get("shell","cmd","package","path",pkg)
        m=re.fullmatch(r"package:(/data/app/(?:~~[A-Za-z0-9_-]+={0,2}/)?"+re.escape(pkg)+
                       r"-[A-Za-z0-9_-]+={0,2}/base\.apk)",raw)
        need(m is not None)
        path=m[1]
        need(self.get("shell","sha256sum",path)==expected+"  "+path)
    def processes(self):
        rows=self.get("shell","ps","-A","-o","PID,UID,NAME").splitlines()
        need(1<len(rows)<=4096 and rows[0].split()==["PID","UID","NAME"])
        out=[]
        for row in rows[1:]:
            v=row.split(None,2);need(len(v)==3 and re.fullmatch("[0-9]{1,10}",v[0]))
            out.append((int(v[0]),v[1],v[2]))
        return out
    def related(self,row):
        _,uid,name=row
        return uid in {str(self.uid),"u0_a"+str(self.uid-10000),str(self.test_uid),"u0_a"+str(self.test_uid-10000)} or name in (APP,TEST) or name.startswith(APP+":") or name.startswith(TEST+":")
    def absent(self):
        need(not any(self.related(row) for row in self.processes()))
    def exact_live(self,pid):
        candidates=[r for r in self.processes() if self.related(r)]
        need(len(candidates)==1 and candidates[0][0]==pid and candidates[0][2]==APP and
             candidates[0][1] in {str(self.uid),"u0_a"+str(self.uid-10000)})
        raw=self.get("shell","run-as",APP,"cat",f"/proc/{pid}/stat")
        m=re.fullmatch(r"([0-9]+) \((.*)\) ([^\n]+)",raw)
        need(m and int(m[1])==pid)
        fields=m[3].split();need(len(fields)>19 and fields[0] not in ("Z","X","x") and re.fullmatch("[0-9]{1,20}",fields[19]))
        start=int(fields[19]);need(start>0)
        need(candidates[0] in self.processes())
        return start
    def proof_status(self,raw,phase):
        """Only the instrumentation status channel exposes nonsecret identity.
        No host cat or stat of a private app file; phase2 independently checks its
        persisted phase1 marker using nofollow FD, mode, UID, nlink and size.
        """
        need(phase in ("1-ready","2-live","2-done"))
        s=raw.decode("utf8").replace("\r\n","\n")
        pattern=r"(?m)^INSTRUMENTATION_STATUS: hypouOfflineProcessProof="+re.escape(phase)+r":([0-9a-f]{32}):([1-9][0-9]{0,9}):([1-9][0-9]{0,19}):([0-9]{5})\nINSTRUMENTATION_STATUS_CODE: 2$"
        found=list(re.finditer(pattern,s));need(len(found)<=1)
        if not found:return None
        m=found[0];need(m[1]==self.b["nonce"] and int(m[4])==self.uid)
        pid,start=int(m[2]),int(m[3]);need(1<pid<2**31)
        return (pid,start,self.uid)
    def launch(self,phase,expected_old=None):
        need(phase in (1,2));self.check_device();self.absent()
        test="phase1PersistThenAwaitProcessKill" if phase==1 else "phase2FreshProcessRestoresAndRequiresExplicitRetry"
        args=["-s",SERIAL,"shell","am","instrument","-w","-r",
              "-e","class",CLASS+"#"+test,"-e","hypouProcessGate","offline-process-death-v1",
              "-e","hypouProcessPhase",str(phase),"-e","hypouProcessNonce",self.b["nonce"]]
        if phase==2:
            need(type(expected_old) is tuple and len(expected_old)==3 and
                 all(type(x) is int and x>0 for x in expected_old) and expected_old[2]==self.uid)
            old=self.b["nonce"]+":"+":".join(map(str,expected_old))
            need(re.fullmatch(r"[0-9a-f]{32}:[1-9][0-9]{0,9}:[1-9][0-9]{0,19}:[0-9]{5}",old))
            args.extend(["-e","hypouProcessExpectedOld",old])
        else:need(expected_old is None)
        return self.popen(*args,RUNNER)
    def await_live(self,p,phase):
        deadline=time.monotonic()+60
        data=bytearray();fd=p.stdout.fileno()
        while time.monotonic()<deadline:
            need(p.poll() is None)
            if not select.select([fd],[],[],min(.2,max(0,deadline-time.monotonic())))[0]:continue
            chunk=os.read(fd,min(4096,65536+1-len(data)));need(chunk)
            data.extend(chunk);need(len(data)<=65536)
            # Decode only complete lines: split UTF8 codepoint/chunk never turns
            # a partial line into false readiness.
            end=data.rfind(b"\n")
            if end>=0:
                m=self.proof_status(bytes(data[:end+1]),phase)
                if m is not None:
                    need(self.exact_live(m[0])==m[1]);self.check_device();need(p.poll() is None)
                    return m,bytes(data)
        raise Hold("Offline process readiness timeout")
    def force_stop(self,expected=None,p=None):
        self.check_device()
        if expected is not None:
            # Last independent live identity and still-running instrumentation
            # immediately before the exact package force-stop, no intervening lookups.
            need(p is not None and p.poll() is None and self.exact_live(expected[0])==expected[1])
            need(p.poll() is None)
        need(self.get("shell","am","force-stop","--user","0",APP)=="")
        deadline=time.monotonic()+10
        while time.monotonic()<deadline:
            if not any(self.related(row) for row in self.processes()):
                self.check_device();self.absent();return
            time.sleep(.15)
        raise Hold("Offline process stop not confirmed")
    def complete(self,p,phase,prefix,identity):
        deadline=time.monotonic()+90
        left=65536-len(prefix);need(left>0)
        raw=prefix+read_bounded(p,deadline,left);p.wait(timeout=max(.01,deadline-time.monotonic()))
        s=raw.decode("utf8").replace("\r\n","\n")
        if phase==1:
            # Recognize only the known Android instrumentation process-death
            # termination. Other runner-specific abort output is HOLD, not PASS.
            need(self.proof_status(raw,"1-ready")==identity and
                 len(re.findall(r"(?m)^INSTRUMENTATION_RESULT: shortMsg=Process crashed\.$",s))==1 and
                 len(re.findall(r"(?m)^INSTRUMENTATION_CODE: 0$",s))==1 and
                 "OK (1 test)" not in s and "FAILURES!!!" not in s and
                 "Required externally observed process death did not occur" not in s)
        else:
            need(self.proof_status(raw,"2-live")==identity and self.proof_status(raw,"2-done")==identity and
                 p.returncode==0 and len(re.findall(r"(?m)^OK \(1 test\)$",s))==1 and
                 len(re.findall(r"(?m)^INSTRUMENTATION_CODE: -1$",s))==1 and
                 "FAILURES!!!" not in s and "INSTRUMENTATION_FAILED" not in s and
                 "shortMsg=" not in s)
        # Require exactly one phase1 or exactly two phase2 custom events.
        need(len(re.findall(r"(?m)^INSTRUMENTATION_STATUS: hypouOfflineProcessProof=",s))==phase)
        return hashlib.sha256(raw).hexdigest()
def run_owned(adb,env,receipt_raw,receipt_pin):
    """Held library hook; caller must verify daemon + disposable emulator ownership,
    build provenance, exact app/test APK, explicit run authorization, and outer
    cleanup of emulator/app data even on failure. This function does not start CI.
    """
    b=exact_binding(receipt_raw,receipt_pin)
    dev=None;p=None
    try:
        dev=OwnedDevice(adb,env,b)
        p=dev.launch(1)
        first,prefix=dev.await_live(p,"1-ready")
        dev.force_stop(first,p);dev.absent()
        old_output=dev.complete(p,1,prefix,first);stop_child(p);p=None
        dev.check_both_installed();dev.absent()
        p=dev.launch(2,first)
        second,prefix=dev.await_live(p,"2-live")
        need(first[0]!=second[0] and first[1]<second[1] and first[2]==second[2])
        new_output=dev.complete(p,2,prefix,second);stop_child(p);p=None
        dev.check_both_installed();dev.force_stop();dev.absent()
        return {"schema":"hypou-offline-process-death-observed-v1","buildReceiptSha256":receipt_pin,
                "source":b["source"],"runId":b["runId"],"appApkSha256":b["appApkSha256"],
                "testApkSha256":b["testApkSha256"],"fixtureSourceSha256":SOURCE_SHA,
                "phase1ReadyAndExternallyKilled":True,"phase1JUnitPass":False,
                "phase2JUnitPass":True,"distinctPidAndLaterStart":True,"sameBootAndUid":True,
                "oldOutputSha256":old_output,"newOutputSha256":new_output,
                "offlineMainActivityColdLaunch":True,"androidKeyStoreSyntheticSessionReopenedAndCleared":True,
                "realMarketStoreSyntheticRetryAndPhotoCleanup":True,"backendTested":False,
                "providerTested":False,"emulatorDataCleanupVerified":False}
    finally:
        if p is not None:
            try:
                # Never signal an unrelated device on identity drift.
                if dev is not None:
                    dev.check_both_installed();dev.force_stop()
            finally:stop_child(p)
        # Caller must destroy the exact ephemeral emulator and verify residue.
        # No standalone PASS or automatic cleanup/force-stop outside this owned hook.

if __name__=="__main__":raise SystemExit("HOLD: no standalone execution")
