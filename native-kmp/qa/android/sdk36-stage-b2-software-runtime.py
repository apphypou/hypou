"""Separate Stage B2 software-off smoke: actual API36 compact geometry/recreate only.
No provider, physical device, release, extra host privileges or aggregate claim.
Exact source-owned helper; never accepts accelerator on or alternate selectors.
"""
import os,re,runpy,sys,json,hashlib,subprocess,time,stat
from pathlib import Path
from xml.etree import ElementTree as ET
ROOT=Path("qa/android")
B=runpy.run_path(str(ROOT/"combined-isolated-coverage.py"),run_name="_immutable_owner_and_raw")
C=runpy.run_path(str(ROOT/"sdk36-stage-b2-software-compile.py"),run_name="_same_owned_compile")
F=runpy.run_path(str(ROOT/"sdk36-stage-b2-software-owner.py"),run_name="_immutable_host_generation")
V=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_immutable_case_collector")
require=B["require"];sha=B["sha"];proof=B["proof"];load=C["load"];write=B["write"]
COHORTS={"api36-compact-gestural-f1-software":{"sdk":36,"window":"compact","nav":"gestural","font":"1.0","ids":["app.hypou.nativepreview.AndroidTarget36WindowBehaviorProof#actualWindowSafeChromeAndActivityRecreationRetainsSelection"]}}
NAV_PREFIX="com.android.internal.systemui.navbar."
def selected():
    k=os.environ.get("HYPOU_SDK36_COHORT","")
    require(k in COHORTS)
    c=COHORTS[k];require(len(c["ids"])==len(set(c["ids"])) and all(B["PATTERN"].fullmatch(x) for x in c["ids"]))
    return k,c
def identity():
    k,c=selected();i=C["identity"]()
    require(i["cohort"]==k)
    return {"schema":1,"source":i["source"],"parent":i["parent"],"parentTree":i["parentTree"],"runId":i["runId"],"runAttempt":"1",
            "scope":"offline-target36-software-smoke-geometry","cohort":k,"expectedDeviceApi":c["sdk"],"targetSdk":36,
            "window":c["window"],"navigation":c["nav"],"fontScale":c["font"],
            "priorStageB1CompileReceipt":C["PRIOR_STAGE_B1"],"priorStageB2HeldReceipt":C["PRIOR_STAGE_B2_HELD"],"accelerationMode":"software-off","provider":False,"production":False,"staging":False,
            "physical":False,"releaseValidated":False,"aggregateValidated":False,"syntheticOnly":True}
def same(j):
    i=identity();return type(j) is dict and all(type(j.get(k)) is type(v) and j.get(k)==v for k,v in i.items())
def apks():
    p=proof();j=load(p/"sdk36-stage-b2-compile.json");i=C["identity"]()
    require(all(type(j.get(k)) is type(v) and j.get(k)==v for k,v in i.items()))
    require(j["target36Compiled"] is True and j["target36RuntimeValidated"] is False and j["compileSdk"]==36 and j["targetSdk"]==36 and j["minSdk"]==24)
    require(j["ordinaryOffReceiptSha256"]==sha(p/"selection-off.json") and j["gradleReceiptSha256"]==sha(p/"sdk36-stage-b2-gradle.json") and j["platformReceiptSha256"]==sha(p/"sdk36-stage-b2-platform.json"))
    s=load(p/"sdk36-stage-b2-platform.json")
    require(s["platform"]==C["sdk_snapshot"]() and C["gradle_ok"](load(p/"sdk36-stage-b2-gradle.json"),s["platform"]))
    off,app=B["off_receipt"](p);require(sha(app)==j["appSha256"]==off["apkSha256"] and j["appManifestSha256"]==off["manifestSha256"])
    sdk=Path(os.environ["ANDROID_HOME"]);an=sdk/"cmdline-tools/latest/bin/apkanalyzer"
    require(C["app_manifest_ok"](B["fixed_capture"]([str(an),"manifest","print",str(app)])))
    require(set(j["testApks"])==set(C["TEST_MODULES"]) and set(j["libraryAars"])==set(C["MODULES"])-{"androidApp"})
    for m,t in j["testApks"].items():
        path=B["apk_path"](m);require(sha(path)==t["sha256"])
        r=B["fixed_capture"]([str(an),"manifest","print",str(path)])
        require(hashlib.sha256(r).hexdigest()==t["manifestSha256"])
        meta=C["manifest_ok_target36"](r,m,B["TEST_MANIFESTS"])
        require(all(type(t.get(k)) is type(v) and t.get(k)==v for k,v in meta.items()) and sha(path)==t["sha256"])
    for m,t in j["libraryAars"].items():require(sha(Path(m)/"build/outputs/aar"/(m+"-debug.aar"))==t["sha256"])
    require(sha(app)==j["appSha256"])
    return {"compileSha256":sha(p/"sdk36-stage-b2-compile.json"),"offSha256":sha(p/"selection-off.json"),"appSha256":j["appSha256"],"appTestSha256":j["testApks"]["androidApp"]["sha256"]}
def image_snapshot():
    _,c=selected();sdk=Path(os.environ["ANDROID_HOME"]).resolve(strict=True)
    root=sdk/"system-images"/("android-"+str(c["sdk"]))/"google_apis/x86_64"
    p=root/"source.properties";raw=C["path_bytes"](p,65536);props=C["props"](raw)
    require(props.get("AndroidVersion.ApiLevel")==str(c["sdk"]) and props.get("AndroidVersion.CodeName","REL") in ("","REL"))
    require(props.get("SystemImage.Abi")=="x86_64" and props.get("SystemImage.TagId")=="google_apis")
    rev=props.get("Pkg.Revision","");require(re.fullmatch(r"[1-9][0-9]{0,3}",rev))
    q=root/"package.xml";xml=C["path_bytes"](q,65536);doc=ET.fromstring(xml)
    pkg="system-images;android-"+str(c["sdk"])+";google_apis;x86_64"
    loc=[x for x in doc if x.tag.split("}")[-1]=="localPackage"]
    require(len(loc)==1 and loc[0].get("path")==pkg and loc[0].get("obsolete") not in ("true","1"))
    def tags(t):return [x.text for x in loc[0].iter() if x.tag.split("}")[-1]==t]
    require(tags("api-level")==[str(c["sdk"])] and tags("abi")==["x86_64"])
    tagid=[x.text for y in loc[0].iter() if y.tag.split("}")[-1]=="tag" for x in y if x.tag.split("}")[-1]=="id"]
    require(tagid==["google_apis"])
    img=root/"system.img";require(0<img.stat().st_size<=8_000_000_000)
    emu=sdk/"emulator/emulator";require(emu.is_file())
    return {"sdk":c["sdk"],"abi":"x86_64","tag":"google_apis","revision":rev,"sourcePropertiesSha256":hashlib.sha256(raw).hexdigest(),
            "packageXmlSha256":hashlib.sha256(xml).hexdigest(),"systemImageSha256":sha(img),"emulatorSha256":sha(emu)}
def args_ok(argv):
    a=B["owner_args"](*argv)
    require(Path(a[0]).resolve(strict=True)==(Path(os.environ["ANDROID_HOME"]).resolve(strict=True)/"platform-tools/adb"))
    return a
def kvm_category():
    # Fixed read-only metadata classification; no device open, permissions,
    # UID/GID values, command output or capability claim.
    p=Path("/dev/kvm")
    try:first=p.lstat()
    except FileNotFoundError:return "KVM_ABSENT"
    except OSError:return "KVM_NODE_HELD"
    try:
        if not stat.S_ISCHR(first.st_mode):return "KVM_NODE_HELD"
        allowed=os.access(p,os.R_OK|os.W_OK,effective_ids=True)
        second=p.lstat()
        if (first.st_dev,first.st_ino,first.st_mode)!=(second.st_dev,second.st_ino,second.st_mode):return "KVM_NODE_HELD"
        return "KVM_RW_ACCESSIBLE" if allowed else "KVM_INACCESSIBLE"
    except (OSError,NotImplementedError):return "KVM_NODE_HELD"
def software_preflight():
    p=proof();state=kvm_category()
    library=Path("/usr/lib/x86_64-linux-gnu/libpulse.so.0").exists()
    write(p/"b2-host-preflight.json",{**identity(),"kvmState":state,"libraryReady":library,"noPrivilegeChange":True})
    return 0 if state in ("KVM_ABSENT","KVM_INACCESSIBLE","KVM_RW_ACCESSIBLE") and library else 2
def software_host_state(a):
    adb,serial,pid,shell,generation=a
    if not (Path("/proc")/str(pid)).exists():return "HOST_ABSENT"
    return "HOST_EXACT" if F["host_binding"](pid,shell)==generation else "HOST_HELD"
def software_cleanup_list(a):
    require(os.environ.get("ANDROID_SERIAL")==a[1] and not any(os.environ.get(k) for k in F["ENV_NAMES"]))
    return B["CLEANUP_CATEGORIES"][B["confirm_empty_after_owned_exit"](a,Path("/proc")/str(a[2]),F)]
def boot_state(state,elapsed):
    require(state in ("HOST_BIND_HELD","DEVICE_BOOT_HELD","DEVICE_BOOT_TIMEOUT","DEVICE_BOOT_OBSERVED"))
    require(re.fullmatch(r"0|[1-9][0-9]{0,3}",elapsed) is not None and 0<=int(elapsed)<=1200)
    require(state!="DEVICE_BOOT_OBSERVED" or int(elapsed)<1190)
    require(state!="DEVICE_BOOT_TIMEOUT" or 1190<=int(elapsed)<=1200)
    write(proof()/"b2-software-boot.json",{**identity(),"state":state,"elapsedSeconds":int(elapsed),"coldBootBudgetSeconds":1200,"probeCutoffSeconds":1190})
    return 0
def base_owner(a):
    adb,serial,pid,shell,generation=a;_,c=selected()
    if serial!="emulator-5556" or os.environ.get("ANDROID_SERIAL")!=serial or any(os.environ.get(k) for k in F["ENV_NAMES"]):return False
    if F["host_binding"](pid,shell)!=generation:return False
    devices=F["fixed_command"]([adb,"devices"],maximum=128).replace(b"\r",b"")
    if devices!=b"List of devices attached\nemulator-5556\tdevice\n\n":return False
    def get(*x):return F["fixed_command"]([adb,"-s",serial,"shell",*x],maximum=64).replace(b"\r",b"")
    if get("getprop","ro.build.version.sdk")!=str(c["sdk"]).encode()+b"\n" or get("getprop","sys.boot_completed")!=b"1\n":return False
    if get("getprop","ro.product.cpu.abi")!=b"x86_64\n" or get("getprop","ro.hardware") not in (b"ranchu\n",b"goldfish\n") or get("am","get-current-user")!=b"0\n":return False
    avd=[get("getprop",k) for k in ("ro.boot.qemu.avd_name","ro.kernel.qemu.avd_name")]
    qemu=[get("getprop",k) for k in ("ro.boot.qemu","ro.kernel.qemu")]
    return (all(x in (b"\n",b"hypou_native_qa\n") for x in avd) and b"hypou_native_qa\n" in avd and
            all(x in (b"\n",b"1\n") for x in qemu) and b"1\n" in qemu and F["host_binding"](pid,shell)==generation)
def guest(a,*command,limit=65536):
    return F["fixed_command"]([a[0],"-s",a[1],"shell",*command],timeout=5,maximum=limit).replace(b"\r",b"")
def owner(a):
    return base_owner(a) and guest(a,"settings","get","global","airplane_mode_on",limit=16)==b"1\n" and base_owner(a)
def mutate(a,*command,offline=True):
    require(owner(a) if offline else base_owner(a))
    p=subprocess.run([a[0],"-s",a[1],"shell",*command],stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=12)
    require(p.returncode==0 and (owner(a) if offline else base_owner(a)))
def ascii_lines(b,limit=65536):
    require(0<len(b)<=limit and b.endswith(b"\n") and all(x==10 or 32<=x<=126 for x in b))
    return b.decode("ascii").splitlines()
def display(a):
    size=ascii_lines(guest(a,"wm","size",limit=256));dens=ascii_lines(guest(a,"wm","density",limit=256))
    require(1<=len(size)<=2 and 1<=len(dens)<=2)
    require(re.fullmatch(r"Physical size: [1-9][0-9]{2,3}x[1-9][0-9]{2,3}",size[0]) and re.fullmatch(r"Physical density: [1-9][0-9]{1,3}",dens[0]))
    if len(size)==2:require(re.fullmatch(r"Override size: [1-9][0-9]{2,3}x[1-9][0-9]{2,3}",size[1]))
    if len(dens)==2:require(re.fullmatch(r"Override density: [1-9][0-9]{1,3}",dens[1]))
    w,h=map(int,size[-1].split(": ")[1].split("x"));d=int(dens[-1].split(": ")[1])
    require(72<=d<=1000)
    return {"widthPx":w,"heightPx":h,"densityDpi":d,"sizeOverride":len(size)==2,"densityOverride":len(dens)==2}
def nav_state(a,c,required):
    lines=ascii_lines(guest(a,"cmd","overlay","list","--user","0","android",limit=32768),32768)
    require(lines[0]=="android")
    wanted=NAV_PREFIX+("gestural" if c["nav"]=="gestural" else "threebutton")
    other=NAV_PREFIX+("threebutton" if c["nav"]=="gestural" else "gestural")
    rows={}
    for line in lines[1:]:
        m=re.fullmatch(r"(\[x\]|\[ \]|---) (.+)",line);require(m is not None)
        name=m.group(2)
        if name in (wanted,other):require(name not in rows);rows[name]=m.group(1)
    require(set(rows)=={wanted,other} and all(v in ("[x]","[ ]") for v in rows.values()))
    active=(rows[wanted]=="[x]" and rows[other]=="[ ]" and guest(a,"cmd","overlay","lookup","--user","0","android","android:integer/config_navBarInteractionMode",limit=64)==(b"2\n" if c["nav"]=="gestural" else b"0\n"))
    if required:require(active)
    return wanted,active
def effective_stayon(a):
    setting=guest(a,"settings","get","global","stay_on_while_plugged_in",limit=32)
    require(re.fullmatch(rb"(?:[1-9]|1[0-5])\n",setting));setting=int(setting)
    battery=guest(a,"dumpsys","-t","3","battery",limit=32768).decode("ascii")
    require("UPDATES STOPPED" not in battery)
    bits={}
    for line in battery.splitlines():
        m=re.fullmatch(r"\s*(AC|USB|Wireless|Dock) powered: (true|false)",line)
        if m:require(m.group(1) not in bits);bits[m.group(1)]=m.group(2)=="true"
    require(set(bits)=={"AC","USB","Wireless","Dock"})
    powered=sum(bit for name,bit in (("AC",1),("USB",2),("Wireless",4),("Dock",8)) if bits[name])
    power=guest(a,"dumpsys","-t","3","power",limit=262144).decode("ascii")
    mask=re.findall(r"^\s*mStayOnWhilePluggedInSetting=([1-9]|1[0-5])$",power,re.M)
    state=re.findall(r"^\s*mStayOn=(true|false)$",power,re.M)
    require(mask==[str(setting)] and state==["true"] and setting&powered)
    return {"stayOnMask":setting,"poweredMask":powered}
def wait_read(fn):
    for i in range(4):
        try:return fn()
        except (OSError,ValueError,KeyError,UnicodeError):
            if i<3:time.sleep(1)
    raise ValueError("owned setup readback held")
def screen_timeout(a):
    v=guest(a,"settings","--user","current","get","system","screen_off_timeout",limit=32)
    if v==b"2147483647\n":
        for _ in range(4):
            time.sleep(1);require(owner(a))
            v=guest(a,"settings","--user","current","get","system","screen_off_timeout",limit=32)
            if v!=b"2147483647\n":break
    require(v==b"1800000\n")
def configured(a):
    require(owner(a));_,c=selected()
    disp=display(a)
    if c["window"]=="wide":
        require(disp=={"widthPx":1600,"heightPx":1280,"densityDpi":240,"sizeOverride":True,"densityOverride":True})
    else:
        require(not disp["sizeOverride"] and not disp["densityOverride"] and disp["widthPx"]<disp["heightPx"] and
                disp["widthPx"]*160/disp["densityDpi"]<=500 and disp["heightPx"]*160/disp["densityDpi"]>=520)
    nav_state(a,c,True)
    require(guest(a,"settings","get","global","wifi_on",limit=16)==b"0\n" and guest(a,"settings","get","global","mobile_data",limit=16)==b"0\n")
    require(guest(a,"settings","--user","0","get","system","font_scale",limit=32)==c["font"].encode()+b"\n")
    require(guest(a,"wm","user-rotation",limit=32)==b"lock 0\n")
    require(guest(a,"settings","--user","current","get","system","screen_off_timeout",limit=32)==b"1800000\n")
    stay=effective_stayon(a)
    require(owner(a))
    return {"actualDeviceApi":c["sdk"],"abi":"x86_64","qemuOwned":True,"offlineUser0":True,
            "navModeVerified":True,"fontScaleVerified":True,"rotationZeroLocked":True,"screenTimeoutMs":1800000,
            "display":disp,**stay}
def configure(a):
    require(base_owner(a));p=proof();_,c=selected()
    prior_display=display(a);require(not prior_display["sizeOverride"] and not prior_display["densityOverride"])
    wanted,already=nav_state(a,c,False)
    require(guest(a,"wm","user-rotation",limit=32) in (b"free\n",b"lock 0\n"))
    mutate(a,"cmd","connectivity","airplane-mode","enable",offline=False)
    def read_airplane():
        require(owner(a));return True
    wait_read(read_airplane);mutate(a,"svc","wifi","disable");mutate(a,"svc","data","disable")
    mutate(a,"svc","power","stayon","true");wait_read(lambda:effective_stayon(a))
    mutate(a,"settings","--user","current","put","system","screen_off_timeout","1800000");screen_timeout(a)
    mutate(a,"input","keyevent","KEYCODE_WAKEUP");mutate(a,"wm","dismiss-keyguard")
    if c["window"]=="wide":
        mutate(a,"wm","size","1600x1280");mutate(a,"wm","density","240")
    if not already:mutate(a,"cmd","overlay","enable-exclusive","--user","0","--category",wanted)
    mutate(a,"settings","--user","0","put","system","font_scale",c["font"])
    mutate(a,"wm","user-rotation","lock","0")
    state=wait_read(lambda:configured(a))
    write(p/"b2-guest.json",{**identity(),"preSettingsStockDisplay":prior_display,"configured":state})
def raw_map():
    return {str(p):sha(p) for p in B["xml_paths"]("androidApp")}
def run_cases(a):
    require(owner(a));p=proof();_,c=selected()
    guest_receipt=load(p/"b2-guest.json");require(same(guest_receipt) and guest_receipt["configured"]==configured(a))
    bind=apks();require(not any(B["xml_paths"](m) for m in B["ORDER"]))
    # Exact compile flags and explicit instrumentation runner arguments.
    argv=["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*B["FLAGS"],
          "-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1",
          "-Pandroid.testInstrumentationRunnerArguments.hypouTarget36Gate=isolated-target36-owned-window-v1",
          "-Pandroid.testInstrumentationRunnerArguments.hypouExpectedSdk="+str(c["sdk"]),
          "-Pandroid.testInstrumentationRunnerArguments.hypouExpectedWindow="+c["window"],
          "-Pandroid.testInstrumentationRunnerArguments.hypouExpectedNavMode="+c["nav"],
          "-Pandroid.testInstrumentationRunnerArguments.hypouExpectedFontScale="+c["font"],
          "-Pandroid.testInstrumentationRunnerArguments.hypouRotationOwned="+("true" if any(x.endswith("#actualOwnedCompactRotationRetainsTabTrail") for x in c["ids"]) else "false"),
          "-Pandroid.testInstrumentationRunnerArguments.class="+",".join(c["ids"]),":androidApp:connectedDebugAndroidTest"]
    rc=subprocess.run(argv,stdin=subprocess.DEVNULL).returncode
    require(type(rc) is int and 0<=rc<124)
    require(owner(a) and configured(a)==guest_receipt["configured"] and apks()==bind)
    raw=raw_map();require(raw and not any(B["xml_paths"](m) for m in B["ORDER"] if m!="androidApp"))
    strict=B["strict_cases"](B["xml_paths"]("androidApp"),c["ids"])
    write(p/"b2-run.json",{**identity(),"actualDeviceApi":c["sdk"],"ownerBeforeAfterVerified":True,"compiledApks":bind,
          "guestReceiptSha256":sha(p/"b2-guest.json"),"gradleExit":rc,"rawXmlSha256":raw,"strict":strict})
    return 0 if rc==0 and strict else 1
def verify():
    p=proof();_,c=selected();bind=apks();r=load(p/"b2-run.json");cl=load(p/"b2-cleanup.json");im=load(p/"b2-image.json");g=load(p/"b2-guest.json")
    require(all(same(x) for x in (r,cl,im,g)))
    hp=load(p/"b2-host-preflight.json");require(same(hp) and hp["kvmState"] in ("KVM_ABSENT","KVM_INACCESSIBLE","KVM_RW_ACCESSIBLE") and hp["libraryReady"] is True and hp["noPrivilegeChange"] is True)
    boot=load(p/"b2-software-boot.json");require(same(boot) and boot["state"]=="DEVICE_BOOT_OBSERVED" and type(boot["elapsedSeconds"]) is int and 0<=boot["elapsedSeconds"]<1190 and boot["coldBootBudgetSeconds"]==1200 and boot["probeCutoffSeconds"]==1190)
    require(im["image"]==image_snapshot() and r["actualDeviceApi"]==c["sdk"] and g["configured"]["actualDeviceApi"]==c["sdk"])
    require(r["compiledApks"]==bind and r["guestReceiptSha256"]==sha(p/"b2-guest.json") and r["rawXmlSha256"]==raw_map())
    require(r["ownerBeforeAfterVerified"] is True and r["gradleExit"]==0 and r["strict"] is True and cl["cleanupVerified"] is True and cl["cleanupCategory"]=="VERIFIED")
    strict=B["strict_cases"](B["xml_paths"]("androidApp"),c["ids"]);require(strict and not any(B["xml_paths"](m) for m in B["ORDER"] if m!="androidApp"))
    # The old collect() has a static API35 label. Use only its case-accounting
    # fields, never relabel that old result; actual SDK is independently owned.
    t=V["collect"](Path("."),{"androidApp":c["ids"]})
    require(t["valid"] is True and t["expected"]==t["passed"]==len(c["ids"]) and all(t[k]==0 for k in ("failed","errored","skipped","notRun")))
    require(set(t["modules"]["androidApp"]["results"])==set(c["ids"]) and all(x=="passed" for x in t["modules"]["androidApp"]["results"].values()))
    require(apks()==bind and raw_map()==r["rawXmlSha256"])
    write(p/"b2-observation.json",{**identity(),"actualDeviceApi":c["sdk"],"expected":len(c["ids"]),"passed":len(c["ids"]),
        "failed":0,"errored":0,"skipped":0,"notRun":0,"softwareSmokeVerified":True,"target36RuntimeValidated":False,
        "ownerBeforeAfterVerified":True,"cleanupVerified":True,"rawXmlSha256":r["rawXmlSha256"],
        "fixedReceiptSha256":{name:sha(p/name) for name in ("sdk36-stage-b2-compile.json","selection-off.json","b2-host-preflight.json","b2-software-boot.json","b2-image.json","b2-guest.json","b2-run.json","b2-cleanup.json")}})
    return 0
def main(argv):
    identity();p=proof()
    if argv==["host-preflight"]:return software_preflight()
    if len(argv)==3 and argv[0]=="boot-state":return boot_state(argv[1],argv[2])
    if argv==["image"]:
        write(p/"b2-image.json",{**identity(),"image":image_snapshot()});return 0
    if argv==["verify"]:return verify()
    if len(argv)==6 and argv[0] in ("preowner","owner","host","cleanup-list","configure","run"):
        a=args_ok(argv[1:])
        if argv[0]=="preowner":return 0 if base_owner(a) else 1
        if argv[0]=="owner":return 0 if owner(a) else 1
        if argv[0]=="host":print(software_host_state(a));return 0
        if argv[0]=="cleanup-list":print(software_cleanup_list(a));return 0
        if argv[0]=="configure":configure(a);return 0
        return run_cases(a)
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in B["CLEANUP_CATEGORIES"].values())
        write(p/"b2-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Target36 software smoke held.");raise SystemExit(1)
