"""Compile-only Android process-death overlay artifact checker; no device access."""
import hashlib,json,os,pathlib,re,struct,sys,zipfile
import xml.etree.ElementTree as ET
APP="app.hypou.nativepreview"; TEST=APP+".test"
CLASS=b"Lapp/hypou/nativepreview/OfflineProcessDeathProof;"
METHODS={b"phase1PersistThenAwaitProcessKill",b"phase2FreshProcessRestoresAndRequiresExplicitRetry"}
FIXTURE_SHA="01e3596495740412552837810e1a74c5ff106e4e01f56b8ac2177173a628d30f"
ANDROID="{http://schemas.android.com/apk/res/android}"
def need(x):
    if not x:raise RuntimeError("compile-only proof held")
def digest(path):
    h=hashlib.sha256()
    with open(path,"rb") as f:
        for c in iter(lambda:f.read(65536),b""):h.update(c)
    return h.hexdigest()
def dex_class(raw):
    need(type(raw) is bytes and 112<=len(raw)<=100*1024*1024 and raw[:4]==b"dex\n" and raw[7]==0)
    u32=lambda at:struct.unpack_from("<I",raw,at)[0]
    need(u32(32)==len(raw) and u32(36)==112 and u32(40)==0x12345678)
    def sec(off,width):
        n,start=u32(off),u32(off+4)
        need(n<=2_000_000 and start<=len(raw) and n*width<=len(raw)-start)
        return n,start
    ns,so=sec(56,4);nt,to=sec(64,4);np,po=sec(72,12);nm,mo=sec(88,8);nc,co=sec(96,32)
    def leb(pos):
        value=0
        for ix in range(5):
            need(0<=pos<len(raw))
            b=raw[pos];pos+=1;value|=(b&127)<<(7*ix)
            if not b&128:return value,pos
        raise RuntimeError("unbounded dex")
    def string(index):
        need(0<=index<ns);pos=u32(so+index*4)
        _,pos=leb(pos)
        end=raw.find(b"\0",pos,min(len(raw),pos+4096));need(end>=pos)
        return raw[pos:end]
    def typename(index):
        need(0<=index<nt);return string(u32(to+index*4))
    found=[];provider=False
    for ix in range(nc):
        at=co+ix*32;type_id=u32(at);descriptor=typename(type_id)
        if descriptor.startswith((b"Lcom/google/firebase/messaging/",b"Lio/livekit/")):provider=True
        if descriptor!=CLASS:continue
        need(u32(at+4)&1)
        pos=u32(at+24);need(pos>0)
        counts=[]
        for _ in range(4):
            x,pos=leb(pos);need(x<=nm+ns);counts.append(x)
        for _ in range(counts[0]+counts[1]):
            _,pos=leb(pos);_,pos=leb(pos)
        methods=[]
        for count in counts[2:]:
            j=0
            for _ in range(count):
                delta,pos=leb(pos);j+=delta;need(0<=j<nm)
                flags,pos=leb(pos);code,pos=leb(pos)
                cls,proto,name=struct.unpack_from("<HHI",raw,mo+j*8)
                need(cls==type_id)
                if string(name) in METHODS:
                    need(flags&1 and not flags&(0x8|0x100|0x400) and 0<=proto<np)
                    shorty,ret,params=struct.unpack_from("<III",raw,po+proto*12)
                    need(string(shorty)==b"V" and typename(ret)==b"V" and params==0)
                    need(code>0 and code%4==0 and code+16<=len(raw))
                    insns=u32(code+12);need(insns>0 and insns<=(len(raw)-code-16)//2)
                    methods.append(string(name))
        found.extend([methods])
    return found,provider
def apk_classes(path):
    with zipfile.ZipFile(path) as z:
        names=z.namelist();need(len(names)==len(set(names)) and z.testzip() is None)
        dex=[n for n in names if re.fullmatch(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex",n)]
        need(dex and "classes.dex" in dex and len(dex)<=20)
        found=[];provider=False
        for n in dex:
            need(z.getinfo(n).file_size<=100*1024*1024)
            definitions,contains_provider=dex_class(z.read(n))
            found+=definitions;provider=provider or contains_provider
        return found,provider
def manifest(path,package,test):
    raw=pathlib.Path(path).read_bytes();need(0<len(raw)<=262144)
    root=ET.fromstring(raw)
    need(root.tag=="manifest" and root.attrib.get("package")==package)
    apps=root.findall("application");need(len(apps)==1)
    inst=root.findall("instrumentation")
    if test:
        need(len(inst)==1 and inst[0].attrib.get(ANDROID+"targetPackage")==APP and
             inst[0].attrib.get(ANDROID+"name")=="androidx.test.runner.AndroidJUnitRunner")
        lower=raw.lower()
        need(not any(x in lower for x in (b"com.google.firebase.messaging",b"com.google.android.c2dm",b"io.livekit")))
    else:need(not inst and apps[0].attrib.get(ANDROID+"allowBackup")=="false")
def main(argv):
    need(len(argv)==7)
    app,test,am,tm,off,fixture=map(pathlib.Path,argv[1:])
    need(digest(fixture)==FIXTURE_SHA and app.is_file() and test.is_file() and digest(app)!=digest(test))
    manifest(am,APP,False);manifest(tm,TEST,True)
    app_defs,app_provider=apk_classes(app);need(app_defs==[] and not app_provider)
    actual,test_provider=apk_classes(test);need(not test_provider and len(actual)==1 and len(actual[0])==2 and set(actual[0])==METHODS)
    o=json.loads(off.read_text())
    need(o.get("scope")=="ordinary-android-compile-off" and o.get("apkSha256")==digest(app) and
         o.get("manifestVerified") is True and o.get("staging") is False and
         o.get("providerConfig") is False and o.get("voiceSdkResolved") is False and
         o.get("fcmSdkResolved") is False and o.get("appLaunchedByThisCheck") is False)
    sha=os.environ["GITHUB_SHA"];rid=os.environ["GITHUB_RUN_ID"];attempt=os.environ["GITHUB_RUN_ATTEMPT"]
    need(re.fullmatch("[0-9a-f]{40}",sha) and re.fullmatch("[1-9][0-9]{0,20}",rid) and attempt=="1")
    print(json.dumps({"schema":"hypou-offline-process-death-compile-v1","source":sha,"runId":rid,"runAttempt":attempt,
        "fixtureSourceSha256":FIXTURE_SHA,"appApkSha256":digest(app),"testApkSha256":digest(test),
        "appManifestSha256":digest(am),"testManifestSha256":digest(tm),"ordinaryOffReceiptSha256":digest(off),
        "compiled":True,"fixtureDefinedOnlyInTestApk":True,"exactPhaseMethodsDefined":True,
        "providerFlagsOff":True,"stagingOff":True,"testKnownFcmLiveKitClassesAbsent":True,
        "testKnownProviderManifestEntriesAbsent":True,"testDependencyResolutionProven":False,
        "appLaunched":False,"instrumentationExecuted":False,
        "backendTested":False,"providerTested":False,"apkPublished":False},sort_keys=True))
if __name__=="__main__":main(sys.argv)
