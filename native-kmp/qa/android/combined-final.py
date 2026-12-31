"""Exact full Android release-candidate integration gate; no production/provider activation."""
import hashlib,json,os,re,runpy,secrets,subprocess,sys,time
from pathlib import Path
from xml.etree import ElementTree as ET
ROOT=Path("qa/android")
PARENT="64b5dbe75b8d5f6ac54eb59a26b76a2f3e8e087c"
SUPPLEMENTAL_SOURCE="e7c15a80bb08421b047174be0c1e65c53d40fa26"
BASELINE="d1d3f3fef709bf5c699020f23be2654d06e93cc6"
SUPPLEMENTAL_SHA="6f64a2b070c847822c71a5e9a53f3007c430a521340b8c5c4ef9ad684b7108f2"
SUPPLEMENTAL_ZIP="04c8b456329069143a989810abca96a4f7c0f98be39e1347c2b28ad0378ab896"
DONORS={"legacyHost5":{"source":"c319ef19512ad8a435944472a776263b69fc286d","run":53036170129,"artifact":18359152486,"zipSha256":"46432a3dae0c81b512a246284d9a6354b2cd643baa581d8b43dec262123b540e"},"media165":{"source":"3593bad7a8a46a335072fbc44eae974d9f62c3bf","run":53038083048,"artifact":18361145000,"zipSha256":"0dc179fca7fd58298a2a5662d3d3fc4d562932933a9609f32ea713e9abd892f8"},"logout":{"source":"59a11807198a700455fb45f73951deaf7e29d9f4","run":53035323694,"zipSha256":"b91d13fea90bb7f86660f37a8dada88a03050e51d63207918325899d42f8b9b8"},"region":{"source":"47fd81774a7418f496277c0a8107f14e0a287e96","run":53038629837,"artifact":18360885327,"zipSha256":"ea9bb98fb0ff0755c118802a0968378de8c88ab04713120d82d86feb7114296f"}}
BRANCH="refs/heads/kmp-native/android-final-integrated-diagnostic"
SCOPE="offline-android-full-release-candidate-integration"
TARGET_SHA="41e62b20ecac0619e52412b5bf350d145a34e3d594eb3626bf2fcdb33a9782d5"
API_SHA="83b812f818aec8f882dc2bae2b3f659c4d74a072d341044821c590f48058cfbe"
FULL_SHA="251e30186e72986ebce0104bc4de75bc0a783d595dfa51054b28af2e504256f8"
ORDER=("feature-explore","androidApp","feature-account","feature-comms","feature-market")
API_COUNTS={"androidApp":40,"feature-account":46,"feature-comms":139,"feature-explore":55,"feature-market":93}
HOST_COUNTS={"bridge:jvmTest":24,"feature-account:jvmTest":177,"feature-comms:jvmTest":45,"feature-comms:testDebugUnitTest":157,"feature-explore:jvmTest":114,"feature-market:jvmTest":184,"feature-market:testDebugUnitTest":97,"shared:jvmTest":10,"bridge:testDebugUnitTest":13,"feature-account:testDebugUnitTest":19}
FULL_COUNTS={"androidApp":33,"feature-account":32,"feature-comms":49,"feature-explore":55,"feature-market":78}
HOST_TOTAL=840
API_TOTAL=373
PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*")
JVM_PATTERN=re.compile(r"[A-Za-z][A-Za-z0-9_.]*#[A-Za-z][A-Za-z0-9_]*\[jvm\]")
TEST_MANIFESTS={"androidApp":("app.hypou.nativepreview.test","app.hypou.nativepreview","androidx.test.runner.AndroidJUnitRunner"),"feature-account":("app.hypou.account.kmp.test","app.hypou.account.kmp.test","androidx.test.runner.AndroidJUnitRunner"),"feature-market":("app.hypou.market.kmp.test","app.hypou.market.kmp.test","androidx.test.runner.AndroidJUnitRunner"),"feature-comms":("app.hypou.comms.kmp.test","app.hypou.comms.kmp.test","app.hypou.comms.HypouOwnedCommsTestRunner"),"feature-explore":("app.hypou.explore.kmp.test","app.hypou.explore.kmp.test","androidx.test.runner.AndroidJUnitRunner")}
FLAGS=("-Phypou.enableStaging=false","-Phypou.stagingHost=","-Phypou.stagingPublicKey=",
    "-Phypou.androidGoogleEnabled=false","-Phypou.androidGoogleWebClientId=","-Phypou.androidPreviewLinks=false","-Phypou.androidListingVideoStatus=false",
    "-Phypou.enableVoiceSdk=false","-Phypou.androidVoiceEnabled=false","-Phypou.androidLiveKitHost=",
    "-Phypou.enableFcmSdk=false","-Phypou.androidFcmEnabled=false","-Phypou.androidFcmExpectedOrigin=",
    "-Phypou.androidFcmProjectId=","-Phypou.androidFcmExpectedProjectId=","-Phypou.androidFcmSenderId=",
    "-Phypou.androidFcmAppId=","-Phypou.androidFcmExpectedAppId=","-Phypou.androidFcmPublicClientKey=")
def require(v):
    if not v:raise ValueError("supplemental integration gate held")
def regular_path(path):
    return path.is_file() and not any(p.is_symlink() for p in (path,*path.parents))

def sha(path):
    require(regular_path(path))
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def load(path):
    require(regular_path(path) and path.stat().st_size<=2000000)
    return json.loads(path.read_text(encoding="utf-8"))

def write(path,value):
    require(path.parent.is_dir() and not path.parent.is_symlink() and not path.exists() and not path.is_symlink())
    with path.open("x",encoding="utf-8") as f:json.dump(value,f,separators=(",",":"),sort_keys=True);f.write("\n")

def identity():
    s=os.environ.get("GITHUB_SHA","");r=os.environ.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",s) and s!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",r) and os.environ.get("GITHUB_RUN_ATTEMPT")=="1" and os.environ.get("GITHUB_REPOSITORY")=="apphypou/hypou" and os.environ.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"source":s,"parent":PARENT,"runId":r,"runAttempt":"1","scope":SCOPE,"diagnosticOnly":True,"releaseCandidateValidation":True,"ordinaryGateValidated":False,"production":False,"provider":False,"staging":False,"physical":False,
            "baselineSource":BASELINE,"baselineRun":"53037120492","baselineZipSha256":"ea933b95cda0a10a9bff7a6a848caacd4e278c89ee541f0bd80afd01ae41a8ef","baseline860Validated":True,"supplementalSource":SUPPLEMENTAL_SOURCE,"supplementalRun":"53038753221","supplementalZipSha256":SUPPLEMENTAL_ZIP,"supplemental900Validated":True,"donors":DONORS,"priorFinalSource":PARENT,"priorFinalRun":"53040906601","priorFinalZipSha256":"bd950284176da6ad4a1fdc4521b4eadd61a4d42dc5c14b68bb5ae0e90b42a30a","priorFinal1122Of1213Held":True}
def proof():
    p=Path(os.environ["RUNNER_TEMP"])/"hypou-combined-final-proof"
    require(p.is_absolute() and p.is_dir() and not p.is_symlink());return p
def same(j):
    return isinstance(j,dict) and all(j.get(k)==v for k,v in identity().items())
def plan():
    f=ROOT/"expected-instrumentation.json";s=ROOT/"combined-supplemental-inventory.json"
    t=ROOT/"combined-final-inventory.json";p=ROOT/"combined-final-api-inventory.json"
    require(sha(f)==FULL_SHA and sha(s)==SUPPLEMENTAL_SHA and sha(t)==TARGET_SHA and sha(p)==API_SHA)
    full=load(f);prior=load(s);j=load(t)
    require(j.get("schema")==1 and j.get("mandatoryRun")==53037120492 and j.get("mandatoryZipSha256")==identity()["baselineZipSha256"] and j.get("supplementalRun")==53038753221 and j.get("supplementalZipSha256")==SUPPLEMENTAL_ZIP and j.get("donors")==DONORS)
    require(set(full)==set(FULL_COUNTS) and all(len(v)==FULL_COUNTS[k] and len(set(v))==len(v) for k,v in full.items()))
    require(set(j["host"])==set(HOST_COUNTS) and set(j["api"])==set(API_COUNTS) and set(j["api"])==set(ORDER))
    for section,counts in ((j["host"],HOST_COUNTS),(j["api"],API_COUNTS)):
        for k,v in section.items():
            pat=JVM_PATTERN if section is j["host"] and k.endswith(":jvmTest") else PATTERN
            require(type(v) is list and len(v)==counts[k] and len(set(v))==len(v) and all(type(x) is str and pat.fullmatch(x) for x in v))
    require(sum(map(len,j["host"].values()))==HOST_TOTAL and sum(map(len,j["api"].values()))==API_TOTAL)
    # The unchanged old supplemental inventory already independently retained
    # every original mandatory host identity; retain it entirely, not only counts.
    require(sum(map(len,prior["host"].values()))==799 and sum(map(len,prior["api"].values()))==101)
    require(all(k in j["host"] and set(v)<=set(j["host"][k]) for k,v in prior["host"].items()))
    require(all(k in j["api"] and set(v)<=set(j["api"][k]) for k,v in prior["api"].items()))
    require(sum(map(len,full.values()))==247 and all(set(v)<=set(j["api"][k]) for k,v in full.items()))
    require(load(p)==j["api"]);return j
def fixed_capture(argv,timeout=25,limit=200000):
    p=subprocess.run(argv,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=timeout)
    require(p.returncode==0 and 0<len(p.stdout)<=limit)
    return p.stdout

def manifest_ok(raw,module):
    a="{http://schemas.android.com/apk/res/android}";m=ET.fromstring(raw);sdk=m.findall("uses-sdk");inst=m.findall("instrumentation");pkg,target,runner=TEST_MANIFESTS[module]
    require(m.tag=="manifest" and m.get("package")==pkg and len(sdk)==1 and len(inst)==1)
    require(sdk[0].get(a+"minSdkVersion")=="24" and sdk[0].get(a+"targetSdkVersion")=="35" and inst[0].get(a+"name")==runner and inst[0].get(a+"targetPackage")==target)
    return {"package":pkg,"targetPackage":target,"runner":runner,"minSdk":24,"targetSdk":35}
def apk_path(module):
    paths=list((Path(module)/"build/outputs/apk/androidTest/debug").glob("*.apk"))
    require(len(paths)==1 and regular_path(paths[0]))
    return paths[0]

def off_receipt(proof):
    off=load(proof/"selection-off.json")
    require(off.get("scope")=="ordinary-android-compile-off" and off.get("manifestVerified") is True and off.get("artifactRows")==110 and off.get("uniqueArtifactRows")==107 and off.get("identicalRepeatedArtifactRows")==3 and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    app=Path("androidApp/build/outputs/apk/debug/androidApp-debug.apk")
    require(sha(app)==off.get("apkSha256"))
    require(all(re.fullmatch("[0-9a-f]{64}",off.get(k,"")) for k in ("manifestSha256","resolutionSha256","buildConfigSha256")))
    configs=[p for p in Path("androidApp/build/generated").rglob("BuildConfig.java")
        if str(p).endswith("/app/hypou/nativepreview/BuildConfig.java")]
    require(len(configs)==1 and sha(configs[0])==off.get("buildConfigSha256"))
    require(re.findall(r"\bboolean\s+HYPOU_ANDROID_LISTING_VIDEO_STATUS\s*=\s*([^;]+);",configs[0].read_text())==["false"])
    return off,app

def camera_apk_binding(path,analyzer,aapt2,package):
    # Existing V2 strict table/path primitives are loaded unchanged, in a
    # separate private namespace for each exact package (never dynamic input).
    require(package in ("app.hypou.nativepreview","app.hypou.comms.kmp.test"))
    before=sha(path)
    m=fixed_capture([str(analyzer),"manifest","print",str(path)],limit=1_000_000)
    p=fixed_capture([str(analyzer),"resources","xml","--file","/res/xml/hypou_chat_camera_paths.xml",str(path)],limit=65536)
    t=fixed_capture([str(aapt2),"dump","resources",str(path)],limit=8*1024*1024)
    v=runpy.run_path(str(ROOT/"camera-compiled-proof.py"),run_name="_exact_camera_table")
    require(v["PACKAGE"]=="app.hypou.nativepreview")
    table=v["exact_resource_table"]
    # The app manifest gate stays byte-for-byte original. Only the isolated
    # test APK's expected package changes for the strict resource table.
    if package=="app.hypou.comms.kmp.test":table.__globals__["PACKAGE"]=package
    rid=table(t)
    require(v["verified_paths"](p))
    if package=="app.hypou.nativepreview":
        binding=v["verified_manifest"](m,rid)
    else:
        root=v["parse"](m);a=v["A"]
        require(root.tag=="manifest" and root.get("package")==package)
        apps=root.findall("application");require(len(apps)==1)
        require(not any(e.get(a+"name") in v["FORBIDDEN"] for e in root if e.tag.startswith("uses-permission")))
        authority=package+".hypou.comms.camera"
        matches=[q for q in root.iter("provider") if q.get(a+"name")==v["PROVIDER"] or authority in q.get(a+"authorities","").split(";")]
        require(len(matches)==1 and matches[0] in apps[0].findall("provider"))
        q=matches[0]
        require(q.attrib=={a+"name":v["PROVIDER"],a+"authorities":authority,a+"exported":"false",a+"grantUriPermissions":"true"})
        children=list(q);require(len(children)==1 and children[0].tag=="meta-data" and len(children[0])==0)
        meta=children[0].attrib
        require(set(meta)=={a+"name",a+"resource"} and meta[a+"name"]=="android.support.FILE_PROVIDER_PATHS")
        require(re.fullmatch(r"0x7f[0-9a-f]{6}",rid))
        if meta[a+"resource"] in ("@xml/hypou_chat_camera_paths","@app.hypou.comms.kmp.test:xml/hypou_chat_camera_paths"):
            binding="EXACT_NAMED_RESOURCE_TABLE"
        else:
            require(meta[a+"resource"]=="@ref/"+rid)
            binding="EXACT_ID_RESOURCE_TABLE"
    decoded,resource=v["apk_receipt"](path)
    require(before==decoded==sha(path))
    return m,{"resourceBinding":binding,"apkSha256":decoded,"manifestXmlSha256":hashlib.sha256(m).hexdigest(),
        "pathsXmlSha256":hashlib.sha256(p).hexdigest(),"resourceTableSha256":hashlib.sha256(t).hexdigest(),
        "binaryPathsEntrySha256":resource,"narrowUriProviderVerified":True,"broadPermissionsAbsent":True}
def camera_binding_ok(j,apk_sha):
    require(type(j) is dict and set(j)=={"resourceBinding","apkSha256","manifestXmlSha256","pathsXmlSha256","resourceTableSha256",
        "binaryPathsEntrySha256","narrowUriProviderVerified","broadPermissionsAbsent"})
    require(j["apkSha256"]==apk_sha and all(re.fullmatch("[0-9a-f]{64}",j[k]) for k in ("manifestXmlSha256","pathsXmlSha256","resourceTableSha256","binaryPathsEntrySha256")))
    require(j["resourceBinding"] in ("EXACT_NAMED_RESOURCE_TABLE","EXACT_ID_RESOURCE_TABLE") and j["narrowUriProviderVerified"] is True and j["broadPermissionsAbsent"] is True)

def bind_apks():
    plan();p=proof();off,app=off_receipt(p)
    analyzer=Path(os.environ["ANDROID_HOME"])/"cmdline-tools/latest/bin/apkanalyzer";aapt2=Path(os.environ["ANDROID_HOME"])/"build-tools/35.0.0/aapt2"
    require(all(x.is_absolute() and x.is_file() for x in (analyzer,aapt2)))
    _,app_camera=camera_apk_binding(app,analyzer,aapt2,"app.hypou.nativepreview");require(app_camera["manifestXmlSha256"]==off["manifestSha256"])
    apks={}
    for m in ORDER:
        path=apk_path(m);before=sha(path)
        if m=="feature-comms":
            raw,camera=camera_apk_binding(path,analyzer,aapt2,"app.hypou.comms.kmp.test");camera_binding_ok(camera,before)
        else:raw=fixed_capture([str(analyzer),"manifest","print",str(path)]);camera=None
        meta=manifest_ok(raw,m);require(sha(path)==before)
        apks[m]={**meta,"sha256":before,"camera":camera}
    write(p/"selection-apks.json",{**identity(),"inventorySha256":TARGET_SHA,"appSha256":sha(app),"offReceiptSha256":sha(p/"selection-off.json"),"appCamera":app_camera,"listingVideoStatusFlagFalse":True,"testApks":apks})
def check_apks():
    p=proof();off,app=off_receipt(p);j=load(p/"selection-apks.json")
    require(same(j) and j.get("inventorySha256")==TARGET_SHA and j.get("appSha256")==sha(app) and j.get("offReceiptSha256")==sha(p/"selection-off.json") and set(j.get("testApks",{}))==set(ORDER))
    require(j.get("listingVideoStatusFlagFalse") is True);camera_binding_ok(j["appCamera"],sha(app));require(j["appCamera"]["manifestXmlSha256"]==off["manifestSha256"])
    for m in ORDER:
        t=j["testApks"][m];pkg,target,runner=TEST_MANIFESTS[m]
        require(t.get("sha256")==sha(apk_path(m)) and [t.get(k) for k in ("package","targetPackage","runner","minSdk","targetSdk")]==[pkg,target,runner,24,35])
        if m=="feature-comms":camera_binding_ok(t["camera"],t["sha256"])
        else:require(t["camera"] is None)
    return j
def owner_lib():
    return runpy.run_path(str(ROOT/"comms-diagnostic/fresh-process.py"),run_name="_feature_owner")

def owner_args(adb,serial,pid,shell,generation):
    require(Path(adb).is_absolute() and serial=="emulator-5556" and re.fullmatch("[1-9][0-9]{0,8}",pid) and re.fullmatch("[1-9][0-9]{0,8}",shell) and re.fullmatch("[1-9][0-9]{0,18}",generation))
    return adb,serial,int(pid),int(shell),generation

def owner_checked(args):
    return owner_lib()["owner"](*owner_args(*args))=="OWNER_EXACT"

def host_state(args):
    adb,serial,pid,shell,generation=owner_args(*args)
    if not (Path("/proc")/str(pid)).exists():return "HOST_ABSENT"
    return "HOST_EXACT" if owner_lib()["host_binding"](pid,shell)==generation else "HOST_HELD"

# Host ADB retires its transport asynchronously after the owned emulator exits.
# Only the exact old singleton may still be retiring; no additional emulator
# or device command, no new signal, and never accept a nonempty list.
_EMPTY_DEVICES=b"List of devices attached\n\n"
_RETIRING_OWNED_DEVICES=frozenset((b"List of devices attached\nemulator-5556\tdevice\n\n",
                                    b"List of devices attached\nemulator-5556\toffline\n\n"))
def confirm_empty_after_owned_exit(a,p,F):
    deadline=time.monotonic()+4
    for attempt in range(4):
        if p.exists():return 5
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        devices=F["fixed_command"]([a[0],"devices"],timeout=min(1.0,remaining),maximum=128).replace(b"\r",b"")
        if p.exists():return 5
        if time.monotonic()>deadline:return 6
        if devices==_EMPTY_DEVICES:return 0
        if devices not in _RETIRING_OWNED_DEVICES or attempt==3:return 6
        remaining=deadline-time.monotonic()
        if remaining<=0:return 6
        time.sleep(min(.2,remaining))
    return 6
CLEANUP_CATEGORIES={0:"VERIFIED",5:"HELD_PROCESS",6:"HELD_DEVICE_LIST",7:"HELD_TRANSPORT"}
def cleanup_list(args):
    a=owner_args(*args)
    require(os.environ.get("ANDROID_SERIAL")==a[1] and not any(os.environ.get(k) for k in ("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_ADDRESS","ANDROID_ADB_SERVER_PORT")))
    return CLEANUP_CATEGORIES[confirm_empty_after_owned_exit(a,Path("/proc")/str(a[2]),owner_lib())]


def host_paths(k):
    m,task=k.split(":");p=Path(m)/"build/test-results"/task
    require(not any(x.is_symlink() for x in (p,*p.parents)))
    if not p.exists():return []
    require(p.is_dir() and not any(q.is_symlink() for q in p.iterdir()))
    files=sorted(p.glob("TEST-*.xml"));require(len(files)<=128 and all(x.is_file() and 0<x.stat().st_size<=2000000 for x in files));return files
def collect_host(task,ids):
    states={};hashes={};unexpected=0;duplicates=0;issues=0;valid=set(ids)
    for p in host_paths(task):
        raw=p.read_bytes();require(b"<!DOCTYPE" not in raw.upper() and b"<!ENTITY" not in raw.upper())
        hashes[str(p)]=hashlib.sha256(raw).hexdigest();root=ET.fromstring(raw);require(root.tag=="testsuite")
        tc=list(root.iter("testcase"));cls=root.get("name")
        require(type(cls) is str and p.name=="TEST-"+cls+".xml" and root.get("tests")==str(len(tc)) and all(c.get("classname")==cls for c in tc))
        require(all(root.get(attr)==str(len(list(root.iter(tag)))) for attr,tag in (("failures","failure"),("errors","error"),("skipped","skipped"))))
        for c in tc:
            name=str(c.get("classname"))+"#"+str(c.get("name"))
            if name not in valid:unexpected+=1;continue
            flags=[x for x in ("failure","error","skipped") if next(c.iter(x),None) is not None]
            if len(flags)>1:issues+=1;continue
            if name in states:duplicates+=1;continue
            states[name]=flags[0] if flags else "passed"
    result={"expected":len(ids),"passed":sum(v=="passed" for v in states.values()),"notRun":len(valid-set(states)),"unexpected":unexpected,"duplicate":duplicates,"issues":issues,"nonpassing":{x:v for x,v in states.items() if v!="passed"},"rawXmlSha256":hashes}
    result["exact"]=result["passed"]==len(ids) and not unexpected and not duplicates and not issues and result["notRun"]==0 and not result["nonpassing"];return result
def host_results():return {k:collect_host(k,v) for k,v in plan()["host"].items()}
def host_runs():
    check_apks();tasks=plan()["host"];require(not any(host_paths(k) for k in tasks))
    groups=[("jvm",sorted(k for k in tasks if k.endswith(":jvmTest")))]
    groups += [(k,[k]) for k in sorted(tasks) if k.endswith(":testDebugUnitTest")]
    statuses={}
    for key,ks in groups:
        if key=="jvm":args=["-PjvmOnly=true",*[":"+k for k in ks]]
        else:
            args=[":"+key]
            for c in sorted(set(x.split("#")[0] for x in tasks[key])):args.extend(["--tests",c])
        try:rc=subprocess.run(["timeout","--kill-after=10s","540s","bash","gradlew","--continue","--console=plain","--no-build-cache",*FLAGS,*args],stdin=subprocess.DEVNULL).returncode
        except OSError:rc=125
        for k in ks:statuses[k]=rc
    j={**identity(),"inventorySha256":TARGET_SHA,"gradleExit":statuses,"tasks":host_results()}
    j["valid"]=set(statuses)==set(tasks) and all(v==0 for v in statuses.values()) and all(v["exact"] for v in j["tasks"].values());write(proof()/"selection-host.json",j)
    return 0 if j["valid"] else 1
def host_verified():
    p=proof()/"selection-host.json"
    if not regular_path(p):return False
    j=load(p);tasks=plan()["host"];require(same(j) and j.get("inventorySha256")==TARGET_SHA and set(j["gradleExit"])==set(j["tasks"])==set(tasks))
    require(j["tasks"]==host_results() and type(j.get("valid")) is bool)
    exact=all(type(v) is int and v==0 for v in j["gradleExit"].values()) and all(v["exact"] for v in j["tasks"].values())
    require(j["valid"]==exact);return exact
def xml_paths(module):
    root=Path(module)/"build/outputs/androidTest-results/connected"
    for p in (root,*root.parents):
        require(not p.is_symlink())
    if not root.exists():return []
    require(root.is_dir())
    require(not any(p.is_symlink() for p in root.rglob("*")))
    paths=sorted(root.rglob("TEST-*.xml"))
    require(len(paths)<=128 and all(p.is_file() and 0<p.stat().st_size<=2000000 for p in paths))
    for p in paths:
        raw=p.read_bytes().upper();require(b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
    return paths

def command(m,ids,nonce=None):
    require(m in ORDER and ids==plan()["api"][m] and ids)
    diag=[]
    if nonce is not None:
        require(m=="feature-comms" and type(nonce) is str and re.fullmatch("[0-9a-f]{32}",nonce))
        # Do not activate the differential legacy typed branch or a focused
        # selector/listener: the full original and supplemental suite is unchanged.
        diag=["-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsDiagnostic="+nonce,
              "-Pandroid.testInstrumentationRunnerArguments.hypouOwnedCommsExitDiagnostic=1"]
    return ["timeout","--kill-after=10s","900s","bash","gradlew","--console=plain",*FLAGS,"-Pandroid.testInstrumentationRunnerArguments.hypouOwnedFocusDiagnostic=1",*diag,"-Pandroid.testInstrumentationRunnerArguments.class="+",".join(ids),":"+m+":connectedDebugAndroidTest"]

# Exact read-only absence probe from the prior independently reviewed owned
# original-case diagnostic. It never guesses a PID or clears a test package.
COMMS_ABSENT_GUEST=r"""exec 2>/dev/null
set -o pipefail || exit 1
export LC_ALL=C
raw=$(pidof app.hypou.comms.kmp.test; rc=$?; printf '|%s' "$rc")
[ "$raw" = '|1' ] && printf 'ABSENT\n'
"""
def comms_absent(args):
    try:
        adb,serial,_,_,_=owner_args(*args)
        if not owner_checked(args):return False
        return owner_lib()["fixed_command"]([adb,"-s",serial,"shell",COMMS_ABSENT_GUEST],timeout=8,maximum=32)==b"ABSENT\n" and owner_checked(args)
    except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):return False

def end_observer(q):
    # This handle belongs only to the optional observer, never the emulator.
    try:owner_lib()["stop"](q)
    except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):pass

def observed_comms(ids,args):
    # The actual Gradle invocation and test outcome stay authoritative. Fixed
    # monitor receipts cannot make it pass or suppress/replace tests.
    p=proof();adb,serial,_,_,_=owner_args(*args)
    names=("comms-observations.json","comms-exit-observations.json","comms-native-observations.json","comms-stock-observations.json")
    clean_paths=all(not (p/n).exists() and not (p/n).is_symlink() for n in names)
    pre=clean_paths and comms_absent(args);started=False;procs=[];nonce=None
    try:
        if pre:
            n=secrets.token_hex(16)
            env={**os.environ,"HYPOU_COMMS_DIAGNOSTIC_NONCE":n}
            try:
                for script,name in (("final-comms-phase-monitor.py",names[0]),("final-comms-stock-exit-monitor.py",names[1])):
                    procs.append(subprocess.Popen([sys.executable,"-I","-B",str(ROOT/script),adb,serial,str(p/name)],
                        env=env,stdin=subprocess.DEVNULL,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL))
                started=len(procs)==2 and all(q.poll() is None for q in procs)
                if started:nonce=n
            except (OSError,subprocess.SubprocessError):pass
            if not started:
                for q in procs:end_observer(q)
                procs=[]
        return subprocess.run(command("feature-comms",ids,nonce),stdin=subprocess.DEVNULL).returncode
    finally:
        # Gradle already waited for the exact module. Allow the exit observer
        # a bounded record-drain interval; terminate only the local handles.
        if started and len(procs)==2 and procs[1].poll() is None:
            try:procs[1].wait(5)
            except (OSError,subprocess.SubprocessError):pass
        for q in procs:end_observer(q)
        post=comms_absent(args)
        details={}
        scopes=dict(zip(names,("optional-full-integration-comms-phase-diagnostic",
            "optional-ordinary-comms-guest-exit-reason","optional-ordinary-comms-guest-native-category",
            "optional-standalone-comms-stock-termination")))
        for n in names:
            f=p/n
            if regular_path(f):
                try:
                    j=load(f);i=identity()
                    if type(j) is dict and type(j.get("schema")) is int and j["schema"]==1 and j.get("scope")==scopes[n] and all(j.get(k)==i[k] for k in ("source","runId","runAttempt")) and j.get("diagnosticOnly") is True and j.get("ordinaryGateValidated") is False:
                        details[n]=sha(f)
                except (ValueError,OSError,KeyError,TypeError):pass
        try:
            write(p/"final-comms-diagnostic-binding.json",{**identity(),"observerStarted":started,
                "preProcessAbsent":pre,"postProcessAbsent":post,
                "ownerBeforeAfterVerified":bool(pre and post),"fixedReceiptSha256":details if started and pre and post else {},
                "diagnosticOnly":True,"affectsGate":False})
        except (ValueError,OSError,KeyError,TypeError,subprocess.SubprocessError):pass
def execute(args):
    target=plan()["api"];check_apks();require(host_verified());require(not any(xml_paths(m) for m in FULL_COUNTS))
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER};stop=False
    for m in ORDER:
        if stop:continue
        try:require(owner_checked(args));check_apks();require(not xml_paths(m))
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            states[m]={"state":"HELD_PRECHECK","gradleExit":None};stop=True;continue
        try:rc=observed_comms(target[m],args) if m=="feature-comms" else subprocess.run(command(m,target[m]),stdin=subprocess.DEVNULL).returncode
        except OSError:states[m]={"state":"HELD_TRANSPORT","gradleExit":None};stop=True;continue
        try:require(owner_checked(args));check_apks()
        except (ValueError,OSError,subprocess.SubprocessError,KeyError):
            states[m]={"state":"HELD_POSTCHECK","gradleExit":rc};stop=True;continue
        if type(rc) is not int or rc<0 or rc>=124:
            states[m]={"state":"HELD_TIMEOUT_OR_TRANSPORT","gradleExit":rc};stop=True;continue
        states[m]={"state":"COMPLETED","gradleExit":rc}
    write(proof()/"selection-module-runs.json",{**identity(),"inventorySha256":TARGET_SHA,"states":states})
    return 0 if all(v["state"]=="COMPLETED" and v["gradleExit"]==0 for v in states.values()) else 1
def independent_strict_xml(target):
    try:
        for module,ids in target.items():
            actual=[]
            for p in xml_paths(module):
                r=ET.fromstring(p.read_bytes());require(r.tag in ("testsuite","testsuites"))
                require(all(next(r.iter(k),None) is None for k in ("failure","error","skipped","notRun","not-run","ignored","disabled")))
                for s in r.iter():
                    if s.tag not in ("testsuite","testsuites"):continue
                    require("tests" not in s.attrib or s.get("tests")==str(sum(1 for _ in s.iter("testcase"))))
                    require(all(k not in s.attrib or s.get(k)=="0" for k in ("failures","errors","skipped","notRun","notrun","not-run","ignored","disabled")))
                actual.extend(c.attrib["classname"]+"#"+c.attrib["name"] for c in r.iter("testcase"))
            require(sorted(actual)==sorted(ids) and len(actual)==len(set(actual)))
        return True
    except (ValueError,OSError,KeyError,ET.ParseError):return False
def verify():
    p=proof();target=plan()["api"];runs=p/"selection-module-runs.json";clean=p/"selection-cleanup.json"
    states={m:{"state":"NOT_RUN_AFTER_HOLD","gradleExit":None} for m in ORDER}
    if regular_path(runs):
        j=load(runs);require(same(j) and j.get("inventorySha256")==TARGET_SHA and set(j.get("states",{}))==set(ORDER));states=j["states"]
    cleanup=False
    if regular_path(clean):
        j=load(clean);require(same(j) and j.get("cleanupCategory") in CLEANUP_CATEGORIES.values() and type(j.get("cleanupVerified")) is bool and j["cleanupVerified"]==(j["cleanupCategory"]=="VERIFIED"));cleanup=j["cleanupVerified"]
    apks=False
    try:check_apks();apks=True
    except (ValueError,OSError,KeyError):pass
    host_ok=host_verified();require(set(target)==set(FULL_COUNTS))
    hashes={str(p):sha(p) for m in target for p in xml_paths(m)}
    collect=runpy.run_path(str(ROOT/"verify-instrumentation.py"),run_name="_feature_verify")["collect"]
    raw=collect(Path("."),target);require(hashes=={str(p):sha(p) for m in target for p in xml_paths(m)})
    modules={};ok=apks and cleanup and host_ok
    for m,ids in target.items():
        z=raw["modules"][m];s=states[m];state=s.get("state");rc=s.get("gradleExit")
        require(state in ("NOT_RUN_AFTER_HOLD","HELD_PRECHECK","HELD_TRANSPORT","HELD_TIMEOUT_OR_TRANSPORT","HELD_POSTCHECK","COMPLETED") and (rc is None or type(rc) is int))
        exact=z["exact"] is True and z["passed"]==len(ids) and state=="COMPLETED" and rc==0;ok=ok and exact
        require(set(z["results"])<=set(ids))
        modules[m]={"state":state,"gradleExit":rc,"ownerBeforeAfterVerified":state=="COMPLETED","expected":len(ids),"passed":z["passed"],"failed":z["failed"],"errored":z["errored"],"notRun":len(z["missing"]),"results":z["results"],"exactPassed":exact}
    # Use the original mandatory CLI verifier independently, then require
    # identical raw result and unmodified XML digest inventory.
    aggregate_exit=0 if all(s["state"]=="COMPLETED" and s["gradleExit"]==0 for s in states.values()) else 1
    original_receipt=p/"original-strict-instrumentation.json"
    require(not original_receipt.exists())
    cli=subprocess.run([sys.executable,"-I","-B",str(ROOT/"verify-instrumentation.py"),".",str(ROOT/"combined-final-api-inventory.json"),str(original_receipt),"--gradle-exit",str(aggregate_exit)],stdin=subprocess.DEVNULL,timeout=60)
    original=load(original_receipt);require(original=={**raw,"inventorySha256":API_SHA,"gradleExitCode":aggregate_exit,"valid":raw["valid"] and aggregate_exit==0})
    require(cli.returncode==(0 if original["valid"] else 1) and hashes=={str(p):sha(p) for m in target for p in xml_paths(m)})
    strict=independent_strict_xml(target);ok=ok and strict and original["valid"]
    report={**identity(),"inventorySha256":TARGET_SHA,"fullApiInventorySha256":API_SHA,"originalTestInventorySha256":FULL_SHA,"original247ApiRetained":247,"original613HostRetained":613,"originalStrictXmlExact":strict,"originalVerifierReceiptSha256":sha(original_receipt),"hostExpected":HOST_TOTAL,"hostAllExact":host_ok,"apiExpected":API_TOTAL,"apiPassed":sum(v["passed"] for v in modules.values()),"combinedExpected":HOST_TOTAL+API_TOTAL,"combinedExactPassed":HOST_TOTAL+API_TOTAL if ok else None,"apksBound":apks,"cleanupVerified":cleanup,"modules":modules,"rawXmlSha256":hashes,"valid":bool(ok),"voiceCaptureReal":False,"cameraActivityLaunched":False,"providerReadValidated":False,"actualAccountDeletion":False,"actualHostVideoProviderRead":False}
    write(p/"selection-observation.json",report);print("Full integration release candidate:", "PASS" if ok else "HELD","API",report["apiPassed"],"/",API_TOTAL,"; provider and production OFF")
    return 0 if ok else 1
def main(argv):
    identity();p=proof()
    if argv==["bind-apks"]:bind_apks();return 0
    if argv==["host-run"]:return host_runs()
    if len(argv)==6 and argv[0] in ("owner","host","cleanup-list","run"):
        if argv[0]=="owner":return 0 if owner_checked(argv[1:]) else 1
        if argv[0]=="host":print(host_state(argv[1:]));return 0
        if argv[0]=="cleanup-list":print(cleanup_list(argv[1:]));return 0
        return execute(argv[1:])
    if len(argv)==2 and argv[0]=="cleanup":
        require(argv[1] in CLEANUP_CATEGORIES.values());write(p/"selection-cleanup.json",{**identity(),"cleanupCategory":argv[1],"cleanupVerified":argv[1]=="VERIFIED"});return 0
    if argv==["verify"]:return verify()
    return 1
if __name__=="__main__":
    try:raise SystemExit(main(sys.argv[1:]))
    except (ValueError,KeyError,TypeError,IndexError,OSError,ET.ParseError,subprocess.SubprocessError):
        print("Full integration fixed gate held.");raise SystemExit(1)
