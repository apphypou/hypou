"""HELD optional disposable offline process-death execution. Linux/API35 only.
No standalone host mutation or network access. Caller creates a fresh anonymous
network namespace with loopback only, drops all privilege, and independently
binds exact compile-only artifact/source. No global ADB stop, broad kill or ACL.
"""
import hashlib,importlib.util,ipaddress,json,os,pathlib,re,secrets,select,shutil,signal,stat,subprocess as sp,sys,tempfile,threading,time
APP="app.hypou.nativepreview";TEST=APP+".test";SERIAL="emulator-5556"
COMPILE_HEAD="b7e511d7f7e7cb35e866c1c4a325d01f719b41fb";COMPILE_RUN="52627419682"
ART=18190555996;ZIP_SHA="ca14db66f5c6167a3bd613fc4d85b6e32412618d87cf5de8a969538b519c25c1"
FIXTURE="01e3596495740412552837810e1a74c5ff106e4e01f56b8ac2177173a628d30f"
DRIVER="e66c8b0e12cb9329b4c210874660056ba3aa97300bc61e1887b086c8209a6c44"
APP_SHA="f918ff1a361a73f29dcbc3bde703d7edf47bbe13e1928ffd907310b2c49cd1f8"
TEST_SHA="dd964ca8c6986a245a30851614d6a050f4280e5374215811771d9c5447e594c6"
COMPILE_RECEIPT="b7fc44d7faf15569b282b6a6f6c57124ab66c1f13d1621728426890f4697104b"
class Hold(RuntimeError):pass
def need(ok):
    if not ok:raise Hold("offline process proof held")
def sha(path):
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def proc(pid):
    p=pathlib.Path("/proc",str(pid))
    try:
        raw=(p/"stat").read_text();m=re.fullmatch(r"([0-9]+) \((.*)\) ([^\n]+)\n?",raw)
        need(m and int(m[1])==pid)
        fields=m[3].split();need(len(fields)>19)
        if fields[0] in ("Z","X","x"):return None
        return (pid,int(fields[19]),p.stat().st_uid,os.readlink(p/"ns/net"),os.readlink(p/"exe"),int(fields[1]))
    except (FileNotFoundError,ProcessLookupError):return None
def pid_match(w):
    now=proc(w[0]);return now is not None and now[:5]==w[:5]
def pidfd_signal(w,sig):
    need(hasattr(os,"pidfd_open") and hasattr(signal,"pidfd_send_signal"))
    try:fd=os.pidfd_open(w[0],0)
    except ProcessLookupError:return
    try:
        if proc(w[0]) is None:return
        need(pid_match(w)) # pidfd refers to that same process, never a reused numeric PID.
        try:signal.pidfd_send_signal(fd,sig)
        except ProcessLookupError:pass
    finally:os.close(fd)
def child_signal(p,sig):
    if p.poll() is not None:return
    w=proc(p.pid)
    if w is None:return
    need(w[5]==os.getpid() and w[2]==os.getuid() and w[3]==ns_current())
    pidfd_signal(w,sig)
def ns_current():return os.readlink("/proc/self/ns/net")
def own_ns_processes(ns):
    rows=[]
    for p in pathlib.Path("/proc").iterdir():
        if not p.name.isdecimal():continue
        try:
            if p.stat().st_uid!=os.getuid():continue
            if os.readlink(p/"ns/net")!=ns:continue
            w=proc(int(p.name))
            if w is not None:rows.append(w)
        except (FileNotFoundError,ProcessLookupError):continue
    return rows
def bounded(argv,env,timeout=12,limit=65536):
    p=sp.Popen(argv,env=env,stdin=sp.DEVNULL,stdout=sp.PIPE,stderr=sp.DEVNULL)
    data=bytearray();deadline=time.monotonic()+timeout
    try:
        fd=p.stdout.fileno()
        while time.monotonic()<deadline:
            if not select.select([fd],[],[],min(.2,max(0,deadline-time.monotonic())))[0]:continue
            chunk=os.read(fd,min(4096,limit+1-len(data)))
            if not chunk:break
            data.extend(chunk);need(len(data)<=limit)
        else:raise Hold("bounded child timeout")
        p.wait(timeout=max(.01,deadline-time.monotonic()))
        need(p.returncode==0)
        return bytes(data).decode("utf8").replace("\r\n","\n").strip()
    finally:
        if p.poll() is None:
            child_signal(p,signal.SIGTERM)
            try:p.wait(timeout=3)
            except sp.TimeoutExpired:child_signal(p,signal.SIGKILL);p.wait(timeout=3)
        p.stdout.close()
def loopback_ip(value):
    try:return ipaddress.ip_network(value,strict=False).is_loopback
    except ValueError:return False
def host_route_gate(env,ns):
    need(ns_current()==ns)
    def j(*args):return json.loads(bounded(["/usr/sbin/ip","-j",*args],env))
    links=j("link","show")
    need(type(links) is list and len(links)==1 and links[0].get("ifname")=="lo" and
         "UP" in links[0].get("flags",[]) and "LOOPBACK" in links[0].get("flags",[]))
    for family in ("-4","-6"):
        addr=j(family,"addr","show")
        need(type(addr) is list and all(x.get("ifname")=="lo" for x in addr))
        for x in addr:
            for a in x.get("addr_info",[]):need(loopback_ip(a["local"]+"/"+str(a["prefixlen"])))
        routes=j(family,"route","show","table","all")
        need(type(routes) is list)
        for route in routes:
            need(route.get("dst") not in (None,"default","0.0.0.0/0","::/0") and
                 route.get("dev")=="lo" and loopback_ip(route["dst"]) and
                 "gateway" not in route and "via" not in route and "multipath" not in route)
def guest_route_gate(adb,boot):
    need(adb("shell","cat","/proc/sys/kernel/random/boot_id")==boot)
    need(adb("shell","settings","get","global","airplane_mode_on")=="1" and
         adb("shell","settings","get","global","wifi_on")=="0" and
         adb("shell","settings","get","global","mobile_data")=="0" and adb("reverse","--list")=="")
    for family,kind in (("-4","inet"),("-6","inet6")):
        # Actual addresses and all routing tables, not just settings or default main table.
        addresses=adb("shell","ip","-o",family,"addr","show")
        for row in addresses.splitlines():
            cols=row.split();need(len(cols)>=4 and cols[0].endswith(":") and
                 cols[1]=="lo" and cols[2]==kind and loopback_ip(cols[3]))
        routes=adb("shell","ip",family,"route","show","table","all")
        for row in routes.splitlines():
            cols=row.split();need(cols and "default" not in cols and "via" not in cols and "nexthop" not in cols)
            dest=cols[1] if cols[0] in ("local","broadcast","unicast") and len(cols)>1 else cols[0]
            need(loopback_ip(dest) and cols.count("dev")==1 and cols.index("dev")+1<len(cols) and cols[cols.index("dev")+1]=="lo")
def base_gate(outer_ns,uid,supervisor=None):
    ns=ns_current();need(ns!=outer_ns and re.fullmatch(r"net:\[\d+\]",ns) and
        os.getuid()==os.geteuid()==uid and uid>0)
    status=dict(line.split(":",1) for line in pathlib.Path("/proc/self/status").read_text().splitlines() if ":" in line)
    for k in ("CapInh","CapPrm","CapEff","CapBnd","CapAmb"):need(int(status[k].strip(),16)==0)
    need(status["NoNewPrivs"].strip()=="1" and stat.S_ISCHR(os.stat("/dev/kvm").st_mode) and os.access("/dev/kvm",os.R_OK|os.W_OK))
    usb=pathlib.Path("/dev/bus/usb")
    need(not usb.exists() or (usb.is_dir() and not any(usb.iterdir())))
    need(hasattr(os,"pidfd_open") and hasattr(signal,"pidfd_send_signal"))
    fd=os.pidfd_open(os.getpid(),0);os.close(fd)
    allowed={os.getpid()} if supervisor is None else {os.getpid(),supervisor}
    need({w[0] for w in own_ns_processes(ns)}==allowed)
    return ns
def wait_until(fn,seconds):
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        if fn():return
        time.sleep(.25)
    raise Hold("offline process boundary timeout")
class Owner:
    def __init__(self,root,env,sdk,ns,supervisor):
        self.root=root;self.supervisor=supervisor;self.env=env;self.launch_env=dict(env,TMPDIR=str(root/"tmp"));self.sdk=sdk;self.ns=ns;self.server=None;self.server_w=None
        self.emulator=None;self.emulator_w=None
        self.adb_bin=(sdk/"platform-tools/adb").resolve(strict=True)
        self.emu_bin=(sdk/"emulator/emulator").resolve(strict=True)
        self.qemu=(sdk/"emulator/qemu/linux-x86_64/qemu-system-x86_64").resolve(strict=True)
    def daemon_gate(self):
        need(self.server is not None and self.server.poll() is None and pid_match(self.server_w))
        rows=bounded(["/usr/bin/ss","-H","-lntp"],self.env,timeout=5).splitlines()
        hits=[]
        for row in rows:
            cols=row.split();need(len(cols)>=5)
            if cols[3].endswith(":5037"):
                need(cols[3]=="127.0.0.1:5037" and re.findall(r"pid=(\d+)",row)==[str(self.server.pid)])
                hits.append(row)
        need(len(hits)==1)
    def adb_global(self,*args,timeout=12):
        self.daemon_gate()
        result=bounded([str(self.adb_bin),"-H","127.0.0.1","-P","5037",*args],self.env,timeout)
        self.daemon_gate();return result
    def adb(self,*args,timeout=12):
        return self.adb_global("-s",SERIAL,*args,timeout=timeout)
    def own_emu(self):
        need(self.emulator is not None and self.emulator.poll() is None)
        w=proc(self.emulator.pid)
        need(w and w[2]==os.getuid() and w[3]==self.ns and w[4] in (str(self.emu_bin),str(self.qemu)))
        if self.emulator_w is not None:need(w[:4]==self.emulator_w[:4])
        self.emulator_w=w
    def start(self):
        # No existing AVD, ADB, keys, daemon or device. All children inherit isolated namespace.
        host_route_gate(self.env,self.ns)
        need({w[0] for w in own_ns_processes(self.ns)}=={os.getpid(),self.supervisor})
        cli=self.sdk/"cmdline-tools/latest/bin/avdmanager"
        image="system-images;android-35;google_apis;x86_64"
        need(cli.is_file() and os.access(cli,os.X_OK))
        result=sp.run([str(cli),"create","avd","-n","hypou_process_qa","-k",image,"--device","pixel_4"],
            env=self.launch_env,input=b"no\n",stdout=sp.DEVNULL,stderr=sp.DEVNULL,timeout=60)
        need(result.returncode==0 and (pathlib.Path(self.env["ANDROID_AVD_HOME"])/"hypou_process_qa.avd").is_dir())
        need({w[0] for w in own_ns_processes(self.ns)}=={os.getpid(),self.supervisor})
        self.server=sp.Popen([str(self.adb_bin),"-L","tcp:127.0.0.1:5037","nodaemon","server"],
            env=self.launch_env,stdin=sp.DEVNULL,stdout=sp.DEVNULL,stderr=sp.DEVNULL,start_new_session=True)
        wait_until(lambda:proc(self.server.pid) is not None,5)
        self.server_w=proc(self.server.pid)
        need(self.server_w and self.server_w[2]==os.getuid() and self.server_w[3]==self.ns and self.server_w[4]==str(self.adb_bin))
        def ready():
            try:self.daemon_gate();return True
            except Hold:return False
        wait_until(ready,10)
        need(self.adb_global("devices")=="List of devices attached")
        self.emulator=sp.Popen([str(self.emu_bin),"-avd","hypou_process_qa","-port","5556","-accel","on",
            "-no-window","-no-audio","-no-snapshot","-wipe-data","-gpu","swiftshader_indirect","-no-boot-anim",
            "-camera-back","none","-camera-front","none"],
            env=self.launch_env,stdin=sp.DEVNULL,stdout=sp.DEVNULL,stderr=sp.DEVNULL,start_new_session=True)
        self.adb("wait-for-device",timeout=150)
        self.own_emu()
        def booted():
            self.own_emu()
            return self.adb("shell","getprop","sys.boot_completed")=="1"
        wait_until(booted,270)
        need(self.adb_global("devices").splitlines()==["List of devices attached",SERIAL+"\tdevice"])
        need(self.adb("shell","getprop","ro.kernel.qemu")=="1" and self.adb("shell","getprop","ro.build.version.sdk")=="35")
        boot=self.adb("shell","cat","/proc/sys/kernel/random/boot_id")
        need(re.fullmatch(r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}",boot))
        for args in (("input","keyevent","KEYCODE_WAKEUP"),("wm","dismiss-keyguard"),("cmd","connectivity","airplane-mode","enable"),("svc","wifi","disable"),("svc","data","disable")):
            self.adb("shell",*args)
        # Wait only for actual radio shutdown/route disappearance; never change interfaces/routes.
        def routes_gone():
            try:guest_route_gate(self.adb,boot);return True
            except Hold:return False
        wait_until(routes_gone,30)
        host_route_gate(self.env,self.ns)
        return boot
    def package_identity(self):
        result={}
        for pkg,pin in ((APP,APP_SHA),(TEST,TEST_SHA)):
            rows=self.adb("shell","cmd","package","list","packages","-U","--user","0",pkg).splitlines()
            hits=[re.fullmatch(r"package:"+re.escape(pkg)+r" uid:([0-9]{5})",row) for row in rows]
            hits=[m for m in hits if m];need(len(hits)==1)
            uid=int(hits[0][1]);need(10000<=uid<100000)
            line=self.adb("shell","cmd","package","path",pkg)
            m=re.fullmatch(r"package:(/data/app/(?:~~[A-Za-z0-9_-]+={0,2}/)?"+re.escape(pkg)+r"-[A-Za-z0-9_-]+={0,2}/base\.apk)",line)
            need(m and self.adb("shell","sha256sum",m[1])==pin+"  "+m[1]);result[pkg]={"uid":uid,"apkSha256":pin}
        need(result[APP]["uid"]!=result[TEST]["uid"])
        return result
    def install(self,artifacts,boot):
        guest_route_gate(self.adb,boot)
        for pkg in (APP,TEST):
            need(self.adb("shell","cmd","package","list","packages","-U","--user","0",pkg)=="")
        for file,pin,options in (("app-debug.apk",APP_SHA,[]),("process-fixture-debug-androidTest.apk",TEST_SHA,["-t"])):
            p=artifacts/file;need(sha(p)==pin)
            rows=self.adb("install","--user","0","--no-streaming",*options,str(p),timeout=60).splitlines()
            need(rows and rows[-1]=="Success" and len(rows)<=3)
        guest_route_gate(self.adb,boot)
    def cleanup(self):
        # Only exact descendants of this privileged-dropped runner in its unique namespace.
        # No blanket kill, global ADB kill-server or unrelated process/namespace cleanup.
        snapshot=own_ns_processes(self.ns);by={w[0]:w for w in snapshot};me=os.getpid()
        def descended(w):
            seen=set()
            while w[5]!=me:
                if w[5] in seen or w[5] not in by:return False
                seen.add(w[5]);w=by[w[5]]
            return True
        owned=[w for w in snapshot if w[0] not in (me,self.supervisor) and descended(w)]
        known={w[0]:w for w in owned}
        need(len(known)==len(snapshot)-2)
        # Stop exact original emulator and daemon, then any captured exact owned descendants.
        for p in (self.emulator,self.server):
            if p is None:continue
            if p.poll() is None:
                w=known.get(p.pid);need(w and pid_match(w))
                pidfd_signal(w,signal.SIGTERM)
                try:p.wait(timeout=12)
                except sp.TimeoutExpired:
                    need(pid_match(w));pidfd_signal(w,signal.SIGKILL);p.wait(timeout=5)
        for w in reversed(owned):
            if pid_match(w):pidfd_signal(w,signal.SIGTERM)
        deadline=time.monotonic()+5
        while time.monotonic()<deadline and any(pid_match(w) for w in owned):time.sleep(.1)
        for w in reversed(owned):
            if pid_match(w):pidfd_signal(w,signal.SIGKILL)
        wait_until(lambda:{w[0] for w in own_ns_processes(self.ns)}=={me,self.supervisor},10)
        need({w[0] for w in own_ns_processes(self.ns)}=={me,self.supervisor})
        host_route_gate(self.env,self.ns)
def load_driver(path):
    need(sha(path)==DRIVER)
    spec=importlib.util.spec_from_file_location("reviewed_offline_process_death",path);need(spec and spec.loader)
    mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod)
    return mod
def main(args):
    def interrupted(signum,frame):raise Hold("offline process proof interrupted")
    signal.signal(signal.SIGTERM,interrupted);signal.signal(signal.SIGINT,interrupted)
    need(len(args)==14)
    sdk,java,temp,artifacts,driver,output=map(pathlib.Path,args[1:7]);outer_ns,uid_s,runtime_id,runtime_source,supervisor_s,root_s,root_ino_s=args[7:]
    uid=int(uid_s);need(re.fullmatch(r"[1-9][0-9]{0,20}",runtime_id) and re.fullmatch(r"[0-9a-f]{40}",runtime_source))
    supervisor=int(supervisor_s);need(os.getppid()==supervisor and supervisor>1)
    ns=base_gate(outer_ns,uid,supervisor)
    need(temp.resolve()==temp and temp.is_dir() and not temp.is_symlink())
    need(output.parent.resolve()==output.parent and not output.exists() and not output.is_symlink())
    need(sha(artifacts/"compile-only.json")==COMPILE_RECEIPT and sha(artifacts/"app-debug.apk")==APP_SHA and sha(artifacts/"process-fixture-debug-androidTest.apk")==TEST_SHA)
    root=pathlib.Path(root_s);st=root.lstat()
    need(root.parent==temp and root.name.startswith("hypou-process-owned-") and root.resolve()==root and
         stat.S_ISDIR(st.st_mode) and st.st_uid==uid and st.st_ino==int(root_ino_s) and not any(root.iterdir()))
    root_key=(st.st_dev,st.st_ino)
    owner=None;watch=None;halt=threading.Event();watch_ok=True;checks=0;stage="setup";proof=None;cleanup=False;host_entry=False;binding=None;before_packages=None;after_packages=None;emu_identity=None
    try:
        for n in ("home","avd","android-user","tmp"):(root/n).mkdir(mode=0o700,exist_ok=False)
        user=__import__("pwd").getpwuid(uid).pw_name
        env={"PATH":"/usr/bin:/bin","LC_ALL":"C","HOME":str(root/"home"),"USER":user,"LOGNAME":user,
             "ANDROID_HOME":str(sdk),"ANDROID_SDK_ROOT":str(sdk),"ANDROID_AVD_HOME":str(root/"avd"),
             "ANDROID_USER_HOME":str(root/"android-user"),"JAVA_HOME":str(java),"ADB_MDNS_AUTO_CONNECT":""}
        host_route_gate(env,ns);host_entry=True
        owner=Owner(root,env,sdk,ns,supervisor)
        stage="boot_route_gate";boot=owner.start()
        stage="install";owner.install(artifacts,boot)
        before_packages=owner.package_identity();emu_identity={"pid":owner.emulator_w[0],"startTicks":owner.emulator_w[1],"uid":owner.emulator_w[2]}
        driver_module=load_driver(driver)
        binding={"schema":"hypou-offline-process-death-build-v1","source":COMPILE_HEAD,"runId":COMPILE_RUN,
            "fixtureSourceSha256":FIXTURE,"appApkSha256":APP_SHA,"testApkSha256":TEST_SHA,"serial":SERIAL,
            "boot":boot,"nonce":secrets.token_hex(16),"api":35,"adbPid":owner.server_w[0],
            "adbStartTicks":owner.server_w[1],"hostNetns":ns,
            "ownedFreshEmulator":True,"soleDevice":True,"freshInstall":True,"providerFlagsOff":True,
            "stagingOff":True,"noInternet":True,"exactBuildVerified":True}
        raw=json.dumps(binding,sort_keys=True,separators=(",",":")).encode()
        pin=hashlib.sha256(raw).hexdigest()
        def monitor():
            nonlocal watch_ok,checks
            try:
                while not halt.is_set():
                    host_route_gate(env,ns)
                    owner.own_emu()
                    need(owner.adb_global("devices").splitlines()==["List of devices attached",SERIAL+"\tdevice"])
                    guest_route_gate(owner.adb,boot)
                    checks+=1
                    if halt.wait(.5):break
            except Exception:
                watch_ok=False
                # Wake main-thread signal handler immediately; reviewed driver finally unwinds.
                if not halt.is_set():signal.raise_signal(signal.SIGTERM)
        # Retain the exact reviewed driver bytes. Narrow runtime subclass adds a
        # synchronous route gate to each phase launch; no change to force-stop cleanup.
        class RouteBoundDevice(driver_module.OwnedDevice):
            def launch(self,phase,expected_old=None):
                need(watch_ok and not halt.is_set())
                host_route_gate(env,ns);guest_route_gate(owner.adb,boot)
                need(watch_ok and not halt.is_set())
                return super().launch(phase,expected_old)
        driver_module.OwnedDevice=RouteBoundDevice
        stage="process_proof";watch=threading.Thread(target=monitor,daemon=True);watch.start()
        proof=driver_module.run_owned(owner.adb_bin,env,raw,pin)
        halt.set();watch.join(55);need(not watch.is_alive() and watch_ok and checks>=2)
        guest_route_gate(owner.adb,boot);host_route_gate(env,ns)
        need(owner.adb_global("devices").splitlines()==["List of devices attached",SERIAL+"\tdevice"])
        after_packages=owner.package_identity();need(before_packages==after_packages)
        need(proof.get("phase1ReadyAndExternallyKilled") is True and proof.get("phase1JUnitPass") is False and
             proof.get("phase2JUnitPass") is True and proof.get("emulatorDataCleanupVerified") is False)
        stage="proof_complete"
    except Exception:
        proof=None
    finally:
        halt.set()
        if watch is not None:watch.join(55)
        try:
            need(watch is None or not watch.is_alive())
            if owner is not None:owner.cleanup()
            else:need({w[0] for w in own_ns_processes(ns)}=={os.getpid(),supervisor})
            st=root.lstat();need((st.st_dev,st.st_ino)==root_key and stat.S_ISDIR(st.st_mode) and root.parent==temp and
                st.st_uid==uid and shutil.rmtree.avoids_symlink_attacks)
            shutil.rmtree(root)
            need(not root.exists() and not root.is_symlink())
            cleanup=True
        except Exception:cleanup=False
    passed=proof is not None and cleanup and stage=="proof_complete"
    receipt={"schema":"hypou-offline-process-death-runtime-v1","runtimeRunId":runtime_id,"runtimeSource":runtime_source,"compileRunId":COMPILE_RUN,
         "compileArtifactId":ART,"compileZipSha256":ZIP_SHA,"compileSource":COMPILE_HEAD,
         "appApkSha256":APP_SHA,"testApkSha256":TEST_SHA,"phase":stage,"passed":passed,"routeChecks":checks,
         "namespaceLoopbackOnly":bool(passed),"hostRouteGatePassedAtEntry":host_entry,
         "guestRouteWatchPassed":bool(passed and watch_ok),"outerOwnedEmulatorAndAvdCleanupVerified":cleanup,
         "providerTested":False,"backendTested":False,"physicalDeviceTested":False}
    if passed:
        proof["emulatorDataCleanupVerified"]=True;receipt["processProof"]=proof
        receipt["verifiedBuildBinding"]=binding;receipt["emulatorIdentity"]=emu_identity
        receipt["packageIdentityBeforeAfter"]=before_packages
    with output.open("x",encoding="utf8") as f:json.dump(receipt,f,sort_keys=True);f.write("\n");f.flush();os.fsync(f.fileno())
    raise SystemExit(0 if passed else 1)
if __name__=="__main__":main(sys.argv)
