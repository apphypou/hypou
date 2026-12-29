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

HERE=pathlib.Path(__file__).resolve().parent
ENV={"PATH":"/usr/sbin:/usr/bin:/sbin:/bin","LC_ALL":"C"}
ns="hypou-tls-"+secrets.token_hex(8)
stage="prerequisites"
owned=False
setup=None
receipt={"scope":"android-api35-disposable-tls-sentinel","passed":False,
    "cleanupVerified":False,"deviceApi":35,"networkNamespaceLoopbackOnly":False,
    "localhostReverseVerified":False,"exactCaAndHostnameVerified":False,
    "systemTrustModified":False,"androidGatewayTested":False,"backend":False,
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
def run(w,apk,testapk):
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
    stage="synthetic-ca"
    ca_der=pki(w)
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
    require("127.0.0.1:8443" not in ports())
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
    # If API35 adbd cannot listen on port443, HOLD here: never adb root,
    # sysctl changes, guest DNS/host overrides, extra listeners or fallback origin.
    adb(w,"reverse","--no-rebind","tcp:443","tcp:8443",observed=checks["installNoRebind"])
    row=adb(w,"reverse","--list",observed=checks["postReverseShape"]).split()
    checks["postReverseShape"]["shapeOk"]=len(row)==3 and row[-2:]==["tcp:443","tcp:8443"]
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
    klass=appid+".AndroidTlsPreflightTest"; method="exactLocalhostTlsRequiresTrustedCaAndCorrectHostname"
    text=adb(w,"shell","am","instrument","-w","-r","-e","class",klass+"#"+method,
             "-e","qaCaDer",ca_der,"-e","qaNonce",nonce,runner,timeout=90)
    # am can return exit0 even for a failed/missing test; require exact test receipt.
    require(text.count("INSTRUMENTATION_STATUS: class="+klass)==2 and
            text.count("INSTRUMENTATION_STATUS: test="+method)==2 and
            re.findall(r"(?m)^INSTRUMENTATION_STATUS_CODE: (-?\d+)$",text)==["1","0"] and
            re.findall(r"(?m)^INSTRUMENTATION_CODE: (-?\d+)$",text)==["-1"] and
            re.search(r"(?m)^OK \(1 test\)$",text) is not None and
            "FAILURES!!!" not in text and "INSTRUMENTATION_FAILED" not in text)
    require((w/"health-received").read_bytes()==b"1\n" and not (w/"unexpected-http").exists())
    require(server.poll() is None)
    links()
    require(adb(w,"shell","settings","get","global","airplane_mode_on")=="1")
    stage="retire-route"
    adb(w,"reverse","--remove","tcp:443")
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
        require(len(sys.argv)==3 and all(os.environ.get(k)==v for k,v in {
            "GITHUB_ACTIONS":"true","RUNNER_ENVIRONMENT":"github-hosted","GITHUB_REPOSITORY":"apphypou/hypou",
            "GITHUB_REF":"refs/heads/kmp-native/android-tls-preflight","RUNNER_OS":"Linux","RUNNER_ARCH":"X64",
            "GITHUB_RUN_ATTEMPT":"1"}.items()))
        SDK=pathlib.Path(os.environ["ANDROID_HOME"]).resolve(strict=True)
        JAVA=pathlib.Path(os.environ["JAVA_HOME_21_X64"]).resolve(strict=True)
        ADB=SDK/"platform-tools/adb"; AVDMANAGER=SDK/"cmdline-tools/latest/bin/avdmanager"
        EMULATOR=SDK/"emulator/emulator"; AAPT=SDK/"build-tools/35.0.0/aapt"
        workspace=pathlib.Path(os.environ["GITHUB_WORKSPACE"]).resolve(strict=True)
        apk,testapk=[pathlib.Path(x).absolute() for x in sys.argv[1:]]
        require(all(not p.is_symlink() and p.resolve(strict=True).is_relative_to(workspace) for p in (apk,testapk)))
        with tempfile.TemporaryDirectory(prefix="hypou-api35-tls-", dir=os.environ["RUNNER_TEMP"]) as wd:
            try: run(pathlib.Path(wd),apk,testapk)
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
