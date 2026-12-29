"""Review-only candidate: disposable API35 + exact localhost TLS sentinel, no app/backend data.

Prerequisites: reviewed offline build compiled the separate fixture test into debug test APK;
official SDK, API35 Google APIs x86_64 image, libpulse0 and KVM already provisioned.
No installs, device privilege changes, DNS override, network policy relaxation, or publication.
"""
from __future__ import annotations
import base64
import hashlib
import json
import os
import pathlib
import pwd
import re
import secrets
import signal
import subprocess as sp
import sys
import tempfile
import time
import zipfile
sys.dont_write_bytecode=True
import account_tls

HERE=pathlib.Path(__file__).resolve().parent
ENV={"PATH":"/usr/sbin:/usr/bin:/sbin:/bin","LC_ALL":"C"}
ns="hypou-tls-"+secrets.token_hex(8)
stage="prerequisites"
owned=False
setup=None
receipt={"scope":"android-api35-disposable-tls-high-port-combined","passed":False,
    "cleanupVerified":False,"deviceApi":35,"networkNamespaceLoopbackOnly":False,
    "localhostReverseVerified":False,"exactCaAndHostnameVerified":False,
    "systemTrustModified":False,"androidGatewayTested":False,"backend":False,
    "inertTlsVerified":False,"defaultAccountTransportVerified":False,"accountAuthSucceeded":False,
    "auth":False,"production":False,"provider":False,"physical":False}

def require(ok):
    if not ok: raise RuntimeError("precondition")
def call(args,timeout=15,env=ENV,observed=None):
    if observed is not None: observed['attempted']=True
    result=sp.run(list(map(str,args)),stdin=sp.DEVNULL,stdout=sp.PIPE,stderr=sp.PIPE,
                   timeout=timeout,env=env,check=False)
    if observed is not None: observed['commandOk']=result.returncode==0
    require(result.returncode==0)
    return "\n".join(result.stdout.decode("utf-8").splitlines()).strip()
def sudo(*args,timeout=15):
    return call(["sudo","-n",*args],timeout=timeout)
def net(*args,timeout=15):
    return sudo("ip","netns","exec",ns,*args,timeout=timeout)
def links():
    rows=json.loads(net("ip","-j","link","show"))
    require(len(rows)==1 and rows[0]["ifname"]=="lo" and "UP" in rows[0]["flags"])
    for family in ("-4","-6"):
        for row in json.loads(net("ip","-j",family,"route","show","table","all")):
            require(row.get("dev")=="lo" and row.get("dst") not in (None,"default","0.0.0.0/0","::/0"))
    require(net("readlink","/proc/self/ns/net") != os.readlink("/proc/self/ns/net"))
def ports():
    return [line.split()[3] for line in net("ss","-H","-lnt").splitlines() if line]
def port8443_drained():
    # Include local and peer endpoints in every TCP state, not just LISTEN.
    for line in net("ss","-H","-tan").splitlines():
        if not line.strip(): continue
        fields=line.split()
        require(len(fields)>=5 and ":" in fields[3] and ":" in fields[4])
        if fields[3].endswith(":8443") or fields[4].endswith(":8443"): return False
    return True
def drain8443():
    wait_until(port8443_drained,80)
def pki(w):
    ca=w/"ca.pem"; ca_key=w/"ca.key"; leaf=w/"leaf.pem"; leaf_key=w/"leaf.key"
    csr=w/"leaf.csr"; ext=w/"leaf-ext.cnf"; der=w/"ca.der"
    openssl="/usr/bin/openssl"
    call([openssl,"req","-x509","-newkey","rsa:2048","-nodes","-sha256","-days","1",
          "-subj","/CN=Hypou local TLS sentinel CA","-addext","basicConstraints=critical,CA:TRUE,pathlen:0",
          "-addext","keyUsage=critical,keyCertSign,cRLSign","-keyout",ca_key,"-out",ca])
    call([openssl,"req","-new","-newkey","rsa:2048","-nodes","-sha256","-subj","/CN=localhost",
          "-keyout",leaf_key,"-out",csr])
    ext.write_text("[leaf]\nbasicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectAltName=DNS:localhost\n")
    call([openssl,"x509","-req","-in",csr,"-CA",ca,"-CAkey",ca_key,"-set_serial","0x"+secrets.token_hex(16),
          "-out",leaf,"-days","1","-sha256","-extfile",ext,"-extensions","leaf"])
    require(call([openssl,"verify","-purpose","sslserver","-verify_hostname","localhost","-CAfile",ca,leaf]).endswith("leaf.pem: OK"))
    call([openssl,"x509","-in",ca,"-outform","DER","-out",der])
    require(100<len(der.read_bytes())<6000 and all(p.stat().st_mode&0o077==0 for p in (ca_key,leaf_key)))
    for p in (ca_key,csr,ext): p.unlink()
    return base64.b64encode(der.read_bytes()).decode("ascii")

def guest(w,*args,timeout=15,observed=None):
    return call(setup+list(args),timeout=timeout,observed=observed)
def adb(w,*args,timeout=15,observed=None):
    return guest(w,ADB,"-s","emulator-5556",*args,timeout=timeout,observed=observed)
def start(w,args,log):
    with (w/log).open("xb") as out:
        return sp.Popen(list(map(str,setup+args)),stdin=sp.DEVNULL,stdout=out,stderr=out,env=ENV)
def exact_devices(w,observed=None):
    data=guest(w,ADB,"devices",observed=observed).splitlines()
    ok=data==["List of devices attached","emulator-5556\tdevice"]
    if observed is not None: observed['shapeOk']=ok
    return ok
def wait_until(predicate,seconds):
    finish=time.monotonic()+seconds
    while time.monotonic()<finish:
        if predicate(): return
        time.sleep(1)
    raise RuntimeError("deadline")
def run(w,apk,testapk,bundle):
    global stage,owned,setup
    stage="prerequisites"
    require(os.getuid()!=0 and (pathlib.Path("/dev/kvm").is_char_device()) and os.access("/dev/kvm",os.R_OK|os.W_OK))
    uid=pwd.getpwuid(os.getuid()).pw_name
    # Separate Android settings/ADB keys; no inherited proxy, ADB server or credentials.
    home=w/"home"; home.mkdir(mode=0o700)
    avd=w/"avd"; avd.mkdir(mode=0o700)
    child_env=ENV|{"HOME":str(home),"USER":uid,"LOGNAME":uid,"ANDROID_HOME":str(SDK),
        "ANDROID_SDK_ROOT":str(SDK),"ANDROID_AVD_HOME":str(avd),"ANDROID_USER_HOME":str(home/".android"),
        "JAVA_HOME":str(JAVA),"ADB_MDNS_AUTO_CONNECT":""}
    # Only the dedicated namespace contains device/ADB listening sockets.
    setup=["sudo","-n","ip","netns","exec",ns,"runuser","-u",uid,"--","env","-i",*[k+"="+v for k,v in child_env.items()]]
    for f in (ADB,AVDMANAGER,EMULATOR,AAPT,JAVA/"bin/java"):
        require(f.is_file() and os.access(f,os.X_OK))
    require((SDK/"system-images/android-35/google_apis/x86_64/system.img").is_file())
    appid="app.hypou.nativepreview"; testid=appid+".test"
    for path,pkg in ((apk,appid),(testapk,testid)):
        require(path.is_file() and not path.is_symlink() and path.stat().st_size>0)
        line=call([AAPT,"dump","badging",path],timeout=30).splitlines()[0]
        require(line.startswith("package: name='"+pkg+"' "))
    receipt.update(appApkSha256=hashlib.sha256(apk.read_bytes()).hexdigest(),
                   testApkSha256=hashlib.sha256(testapk.read_bytes()).hexdigest())
    ca_hash=account_tls.bundle_check(bundle)
    with zipfile.ZipFile(apk) as z:
        require(z.namelist().count("res/raw/hypou_localhost_qa_ca.der")==1 and
                hashlib.sha256(z.read("res/raw/hypou_localhost_qa_ca.der")).hexdigest()==ca_hash)
    receipt["accountCaSha256"]=ca_hash
    stage="synthetic-ca"
    ca_der=pki(w)
    require(hashlib.sha256(base64.b64decode(ca_der)).hexdigest()!=ca_hash)
    nonce=secrets.token_hex(16)
    stage="namespace-create"
    require(not pathlib.Path("/run/netns",ns).exists())
    owned=True # unique name proven absent; clean up even after partial creation
    sudo("ip","netns","add",ns)
    sudo("ip","-n",ns,"link","set","lo","up")
    links()
    require(not ports())
    receipt["networkNamespaceLoopbackOnly"]=True
    stage="create-avd"
    # SDK is preinstalled. AVD creation has no external network in this namespace.
    result=sp.run(list(map(str,setup+[AVDMANAGER,"create","avd","-n","hypou_tls_qa","-k",
                            "system-images;android-35;google_apis;x86_64","--device","pixel_4"])),
        input=b"no\n",stdout=sp.PIPE,stderr=sp.PIPE,env=ENV,timeout=60)
    require(result.returncode==0)
    stage="boot"
    guest(w,ADB,"start-server",timeout=30)
    require(guest(w,ADB,"devices")=="List of devices attached")
    emu=start(w,[EMULATOR,"-avd","hypou_tls_qa","-port","5556","-accel","on","-no-window",
                    "-no-audio","-no-snapshot","-gpu","swiftshader_indirect","-no-boot-anim",
                    "-camera-back","none","-camera-front","none"],"emulator.log")
    adb(w,"wait-for-device",timeout=150)
    def booted():
        require(emu.poll() is None)
        return adb(w,"shell","getprop","sys.boot_completed")=="1"
    wait_until(booted,270)
    require(exact_devices(w) and adb(w,"shell","getprop","ro.build.version.sdk")=="35")
    adb(w,"shell","cmd","connectivity","airplane-mode","enable")
    adb(w,"shell","svc","wifi","disable")
    adb(w,"shell","svc","data","disable")
    require(adb(w,"shell","settings","get","global","airplane_mode_on")=="1")
    links()
    stage="health-server"
    drain8443()
    server=start(w,["/usr/bin/python3",HERE/"health.py",w,nonce],"health.log")
    def ready():
        require(server.poll() is None)
        return (w/"health-ready").is_file()
    wait_until(ready,10)
    require(ports().count("127.0.0.1:8443")==1 and all(not p.endswith(":8443") or p=="127.0.0.1:8443" for p in ports()))
    stage="adb-reverse"
    # Record only booleans for the existing ordered predicates. Never emit ADB output.
    checks={k:{"attempted":False,"commandOk":None,"shapeOk":None} for k in (
        "deviceInventory","initialReverseEmpty","installNoRebind","postReverseShape")}
    receipt["adbReverseChecks"]=checks
    require(exact_devices(w,observed=checks["deviceInventory"]))
    initial=adb(w,"reverse","--list",observed=checks["initialReverseEmpty"])
    checks["initialReverseEmpty"]["shapeOk"]=not initial
    require(not initial)
    # If API35 adbd cannot listen on fixed port8443, HOLD here: never adb root,
    # sysctl changes, guest DNS/host overrides, extra listeners or fallback origin.
    adb(w,"reverse","--no-rebind","tcp:8443","tcp:8443",observed=checks["installNoRebind"])
    row=adb(w,"reverse","--list",observed=checks["postReverseShape"]).split()
    checks["postReverseShape"]["shapeOk"]=len(row)==3 and row[-2:]==["tcp:8443","tcp:8443"]
    require(checks["postReverseShape"]["shapeOk"])
    receipt["localhostReverseVerified"]=True
    stage="install-isolated-debug"
    # Instrumentation APK is a verified separate test package; permit its testOnly manifest.
    # Never add -t to the normal app unless its exact manifest actually declares testOnly.
    manifest=call([AAPT,"dump","xmltree",apk,"AndroidManifest.xml"],timeout=30)
    declarations=re.findall(r"(?m)^\s*A: android:testOnly\(0x01010272\)=\(type 0x12\)(0x[0-9a-fA-F]+)\s*$",manifest)
    require(manifest.count("A: android:testOnly")==len(declarations) and len(declarations)<=1)
    require(all(int(value,16) in (0,0xffffffff) for value in declarations))
    flags=["-t"] if declarations and int(declarations[0],16)==0xffffffff else []
    require(adb(w,"install",*flags,apk,timeout=60)=="Success")
    require(adb(w,"install","-t",testapk,timeout=60)=="Success")
    runner=testid+"/androidx.test.runner.AndroidJUnitRunner"
    require("instrumentation:"+runner+" (target="+appid+")" in adb(w,"shell","pm","list","instrumentation").splitlines())
    stage="exact-test"
    klass=appid+".AndroidTlsPreflightTest"; method="exactHighPortLocalhostTlsRequiresTrustedCaAndCorrectHostname"
    text=adb(w,"shell","am","instrument","-w","-r","-e","class",klass+"#"+method,
             "-e","qaCaDer",ca_der,"-e","qaNonce",nonce,runner,timeout=90)
    # am can return exit0 even for a failed/missing test; require exact test receipt.
    require(text.count("INSTRUMENTATION_STATUS: class="+klass)==2 and
            text.count("INSTRUMENTATION_STATUS: test="+method)==2 and
            re.findall(r"(?m)^INSTRUMENTATION_STATUS_CODE: (-?\d+)$",text)==["1","0"] and
            re.findall(r"(?m)^INSTRUMENTATION_CODE: (-?\d+)$",text)==["-1"] and
            re.search(r"(?m)^OK \(1 test\)$",text) is not None and
            "FAILURES!!!" not in text and "INSTRUMENTATION_FAILED" not in text)
    def inert_markers():
        require((w/"health-received").read_bytes()==b"1\n" and (w/"http-seen").read_bytes()==b"1\n" and
                (w/"tcp-count").read_bytes()==b"1\n"*3 and not (w/"unexpected-http").exists() and
                not (w/"server-error").exists())
    inert_markers()
    require(server.poll() is None)
    links()
    require(adb(w,"shell","settings","get","global","airplane_mode_on")=="1")
    # Retire the first sentinel before the normal-client stage; never rebind ADB.
    (w/"health-stop").touch()
    wait_until(lambda: server.poll() is not None,10)
    require(server.poll()==0)
    inert_markers()
    drain8443()
    receipt.update(inertTlsVerified=True,inertTcpConnections=3)
    stage="account-transport"
    receipt["accountCompleted"]=[]
    account_klass=appid+".AndroidHighPortNormalTransportTest"
    methods=("trustedLocalhostReturnsInvalidCredentials","wrongDnsRejectedByDefaultTls",
             "foreignCaRejectedByDefaultTls","nonLocalhostRejectedByBaseTrust")
    for case,method in zip(account_tls.CASES,methods):
        receipt["accountActiveCase"]=case
        out=w/("account-"+case);out.mkdir(mode=0o700)
        require(exact_devices(w) and adb(w,"reverse","--list").split()==row)
        links()
        drain8443()
        normal=start(w,["/usr/bin/python3",HERE/"account_tls.py","serve",case,bundle,out],"account-"+case+".log")
        def account_ready():
            require(normal.poll() is None)
            return (out/"ready").is_file()
        wait_until(account_ready,20)
        require(ports().count("127.0.0.1:8443")==1 and
                all(not p.endswith(":8443") or p=="127.0.0.1:8443" for p in ports()))
        test=adb(w,"shell","am","instrument","-w","-r","-e","class",account_klass+"#"+method,
                 "-e","hypouFixtureGate","isolated-auth-highport-v1","-e","hypouFixtureCase",case,
                 "-e","hypouFixtureNonce",nonce,runner,timeout=90)
        require(test.count("INSTRUMENTATION_STATUS: class="+account_klass)==2 and
                test.count("INSTRUMENTATION_STATUS: test="+method)==2 and
                re.findall(r"(?m)^INSTRUMENTATION_STATUS_CODE: (-?\d+)$",test)==["1","0"] and
                re.findall(r"(?m)^INSTRUMENTATION_CODE: (-?\d+)$",test)==["-1"] and
                re.search(r"(?m)^OK \(1 test\)$",test) is not None and
                "FAILURES!!!" not in test and "INSTRUMENTATION_FAILED" not in test)
        def account_markers():
            require((out/"tcp-seen").read_bytes()==b"1\n" and not (out/"unexpected-http").exists() and
                    not (out/"server-error").exists())
            if case=="trusted":
                require((out/"http-seen").read_bytes()==b"1\n" and (out/"accepted").read_bytes()==b"1\n")
            else:
                require(not (out/"http-seen").exists() and not (out/"accepted").exists())
        require(normal.poll() is None)
        account_markers()
        if case=="trusted":
            result={"case":case,"acceptedHttp":1,"status":401,"issue":"INVALID_CREDENTIALS","tcpSeen":True}
        else:
            result={"case":case,"acceptedHttp":0,"sslRejected":True,"tcpSeen":True}
        (out/"stop").touch()
        wait_until(lambda: normal.poll() is not None,10)
        require(normal.poll()==0)
        account_markers()
        drain8443()
        links()
        receipt["accountCompleted"].append(result)
    receipt["defaultAccountTransportVerified"]=True
    require(adb(w,"shell","settings","get","global","airplane_mode_on")=="1")
    stage="retire-route"
    adb(w,"reverse","--remove","tcp:8443")
    require(not adb(w,"reverse","--list"))
    receipt["exactCaAndHostnameVerified"]=True
    receipt["passed"]=True

def cleanup():
    # Only this freshly created named namespace and its member processes.
    if not owned: return not pathlib.Path("/run/netns",ns).exists()
    if not pathlib.Path("/run/netns",ns).exists(): return True
    for sig in ("TERM","KILL"):
        ids=sudo("ip","netns","pids",ns).split()
        for pid in ids:
            require(pid.isdecimal() and int(pid)>1)
            # Recheck membership prior to signaling. Never select global adb processes.
            if pid not in sudo("ip","netns","pids",ns).split():
                continue
            try:
                require(ns in sudo("ip","netns","identify",pid).split())
                sudo("kill","-"+sig,pid)
            except RuntimeError:
                # Process may have exited while the namespace remains live.
                require(pid not in sudo("ip","netns","pids",ns).split())
        if not ids: break
        time.sleep(2)
    require(not sudo("ip","netns","pids",ns))
    sudo("ip","netns","delete",ns)
    return not pathlib.Path("/run/netns",ns).exists()

def aborted(*_): raise RuntimeError("interrupted")
if __name__=="__main__":
    signal.signal(signal.SIGINT,aborted); signal.signal(signal.SIGTERM,aborted)
    os.umask(0o077)
    wd=None
    try:
        require(len(sys.argv)==4 and all(os.environ.get(k)==v for k,v in {
            "GITHUB_ACTIONS":"true","RUNNER_ENVIRONMENT":"github-hosted","GITHUB_REPOSITORY":"apphypou/hypou",
            "GITHUB_REF":"refs/heads/kmp-native/android-tls-preflight","RUNNER_OS":"Linux","RUNNER_ARCH":"X64",
            "GITHUB_RUN_ATTEMPT":"1"}.items()))
        SDK=pathlib.Path(os.environ["ANDROID_HOME"]).resolve(strict=True)
        JAVA=pathlib.Path(os.environ["JAVA_HOME_21_X64"]).resolve(strict=True)
        ADB=SDK/"platform-tools/adb"; AVDMANAGER=SDK/"cmdline-tools/latest/bin/avdmanager"
        EMULATOR=SDK/"emulator/emulator"; AAPT=SDK/"build-tools/35.0.0/aapt"
        workspace=pathlib.Path(os.environ["GITHUB_WORKSPACE"]).resolve(strict=True)
        apk,testapk=[pathlib.Path(x).absolute() for x in sys.argv[1:3]]
        bundle=pathlib.Path(sys.argv[3]).absolute()
        expected_bundle=pathlib.Path(os.environ["RUNNER_TEMP"]).resolve(strict=True)/"hypou-highport-account-bundle"
        require(bundle==expected_bundle and bundle.resolve(strict=True)==expected_bundle)
        require(all(not p.is_symlink() and p.resolve(strict=True).is_relative_to(workspace) for p in (apk,testapk)))
        with tempfile.TemporaryDirectory(prefix="hypou-api35-tls-", dir=os.environ["RUNNER_TEMP"]) as wd:
            try: run(pathlib.Path(wd),apk,testapk,bundle)
            finally:
                receipt["cleanupVerified"]=cleanup()
        receipt["cleanupVerified"]=receipt["cleanupVerified"] and not pathlib.Path(wd).exists()
    except Exception as exc:
        receipt["passed"]=False
        receipt["failureClass"]=type(exc).__name__
    finally:
        receipt["stage"]=stage
        receipt["passed"]=receipt["passed"] and receipt["cleanupVerified"]
        print(json.dumps(receipt,sort_keys=True))
        dest=pathlib.Path(os.environ["RUNNER_TEMP"])/"hypou-android-tls-preflight.json"
        with dest.open("x") as f: json.dump(receipt,f)
        sys.exit(0 if receipt["passed"] else 1)
