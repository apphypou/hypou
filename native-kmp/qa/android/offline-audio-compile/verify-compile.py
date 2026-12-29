"""Source-only optional audio/permission compile proof. No device commands or test execution."""
import hashlib,json,os,pathlib,re,shutil,stat,struct,sys,zipfile
import xml.etree.ElementTree as ET
BASE="d3adff93be566bd40bf220012f98c749c492fedb"
APP="app.hypou.nativepreview"; APP_TEST=APP+".test"; COMMS_TEST="app.hypou.comms.kmp.test"
AUDIO=b"Lapp/hypou/nativepreview/OfflineLocalAudioProof;"
VOICE=b"Lapp/hypou/comms/OfflineVoicePermissionProof;"
METHODS={AUDIO:{b"originalPcmWavActualPlatformPauseResumeStopAndRelease",b"originalSilenceEncodedAacMp4ActualPlatformCompletionAndRelease"},
         VOICE:{b"actualInitialOsDenialRefusesBeforeMic",b"actualOsGrantAllowsOnlyExplicitUiGestureWithInertSource",b"actualOsRevocationRefusesBeforeMicInFreshProcess"}}
PINS={"OfflineLocalAudioProof.kt":"85be9ab286d4741ebb0a1b70c0b9f878d6a5121d0a8dbdffea06ffb0204ca640",
      "OfflineVoicePermissionProof.kt":"df954256fb3ec6d2965315050e472e2f1905a9e52be20273a1dd7305f5d27874"}
ANDROID="{http://schemas.android.com/apk/res/android}"
PAYLOAD={"app-debug.apk","audio-platform-debug-androidTest.apk","voice-permission-debug-androidTest.apk",
         "app-manifest.xml","audio-test-manifest.xml","voice-test-manifest.xml","ordinary-off.json","resolved.json"}
def need(ok):
    if not ok:raise RuntimeError("offline audio compile proof held")
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def jread(path,limit=262144):
    need(path.is_file() and not path.is_symlink() and 0<path.stat().st_size<=limit)
    def unique(pairs):
        result={}
        for k,v in pairs:need(k not in result);result[k]=v
        return result
    return json.loads(path.read_text(),object_pairs_hook=unique)
def jwrite(path,data):
    with path.open("x",encoding="utf8") as f:
        json.dump(data,f,sort_keys=True);f.write("\n");f.flush();os.fsync(f.fileno())
def context():
    rid=os.environ["GITHUB_RUN_ID"];attempt=os.environ["GITHUB_RUN_ATTEMPT"];source=os.environ["GITHUB_SHA"]
    need(re.fullmatch(r"[1-9][0-9]{0,20}",rid) and attempt=="1" and re.fullmatch(r"[0-9a-f]{40}",source))
    temp=pathlib.Path(os.environ["RUNNER_TEMP"]).resolve(strict=True)
    need(temp.is_dir() and temp==pathlib.Path(os.environ["RUNNER_TEMP"]))
    return source,rid,temp,temp/("hypou-audio-overlay-"+rid),temp/("hypou-audio-state-"+rid),temp/("hypou-audio-artifact-"+rid)
def identity(root):
    s=root.lstat();need(stat.S_ISDIR(s.st_mode) and not root.is_symlink() and s.st_uid==os.getuid() and (s.st_mode&0o077)==0)
    return {"dev":s.st_dev,"ino":s.st_ino,"uid":s.st_uid,"path":str(root)}
def setup():
    source,rid,temp,root,state,out=context()
    for p in (root,state,out):need(not p.exists() and not p.is_symlink())
    state.mkdir(mode=0o700)
    root.mkdir(mode=0o700)
    jwrite(state/"identity.json",identity(root))
    out.mkdir(mode=0o700)
def dex_classes(raw):
    need(type(raw) is bytes and 112<=len(raw)<=100*1024*1024 and raw[:4]==b"dex\n" and raw[7]==0)
    def u32(at):
        need(0<=at<=len(raw)-4);return struct.unpack_from("<I",raw,at)[0]
    need(u32(32)==len(raw) and u32(36)==112 and u32(40)==0x12345678)
    def sec(off,width):
        n,start=u32(off),u32(off+4)
        need(n<=2_000_000 and start<=len(raw) and n*width<=len(raw)-start)
        return n,start
    ns,so=sec(56,4);nt,to=sec(64,4);np,po=sec(72,12);nm,mo=sec(88,8);nc,co=sec(96,32)
    def leb(pos):
        value=0
        for ix in range(5):
            need(0<=pos<len(raw));b=raw[pos];pos+=1;value|=(b&127)<<(7*ix)
            if not b&128:return value,pos
        raise RuntimeError("unbounded dex")
    def string(index):
        need(0<=index<ns);pos=u32(so+index*4);_,pos=leb(pos)
        end=raw.find(b"\0",pos,min(len(raw),pos+4096));need(end>=pos);return raw[pos:end]
    def typename(index):
        need(0<=index<nt);return string(u32(to+index*4))
    def annotated_test_methods(off):
        need(off>0 and off%4==0 and off+16<=len(raw))
        fields,methods,params=u32(off+4),u32(off+8),u32(off+12)
        need(fields+methods+params<=nm+ns and off+16+8*(fields+methods+params)<=len(raw))
        found=set()
        for k in range(methods):
            p=off+16+8*(fields+k);mid,aset=u32(p),u32(p+4)
            need(mid<nm and aset>0 and aset%4==0)
            n=u32(aset);need(n<=128 and aset+4+4*n<=len(raw))
            junit=0
            for j in range(n):
                a=u32(aset+4+j*4);need(0<a<len(raw))
                tid,after=leb(a+1);_,after=leb(after)
                if typename(tid)==b"Lorg/junit/Test;":
                    need(raw[a]==1);junit+=1
            need(junit<=1)
            if junit:need(mid not in found);found.add(mid)
        return found
    found={};provider=False
    for ix in range(nc):
        at=co+ix*32;type_id=u32(at);desc=typename(type_id)
        if desc.startswith((b"Lcom/google/firebase/messaging/",b"Lcom/google/android/gms/cloudmessaging/",b"Lio/livekit/",b"Lorg/webrtc/",b"Llivekit/org/webrtc/")):provider=True
        if desc not in METHODS:continue
        need(desc not in found and u32(at+4)&1)
        annotations=annotated_test_methods(u32(at+20))
        pos=u32(at+24);need(pos>0)
        counts=[]
        for _ in range(4):
            x,pos=leb(pos);need(x<=nm+ns);counts.append(x)
        for _ in range(counts[0]+counts[1]):_,pos=leb(pos);_,pos=leb(pos)
        actual=[]
        for count in counts[2:]:
            mid=0
            for _ in range(count):
                delta,pos=leb(pos);mid+=delta;need(0<=mid<nm)
                flags,pos=leb(pos);code,pos=leb(pos)
                cls,proto,name=struct.unpack_from("<HHI",raw,mo+mid*8);need(cls==type_id)
                if string(name) in METHODS[desc]:
                    need(mid in annotations and flags&1 and not flags&(0x8|0x100|0x400) and 0<=proto<np)
                    shorty,ret,params=struct.unpack_from("<III",raw,po+proto*12)
                    need(string(shorty)==b"V" and typename(ret)==b"V" and params==0)
                    need(code>0 and code%4==0 and code+16<=len(raw))
                    insns=u32(code+12);need(insns>0 and insns<=(len(raw)-code-16)//2)
                    actual.append(string(name))
        need(len(actual)==len(METHODS[desc]) and set(actual)==METHODS[desc])
        # No extra JUnit method in this fixture may be silently omitted.
        need(len(annotations)==len(actual))
        found[desc]=sorted(x.decode("ascii") for x in actual)
    return found,provider
def apk_classes(path):
    need(path.is_file() and not path.is_symlink() and 0<path.stat().st_size<=100*1024*1024)
    with zipfile.ZipFile(path) as z:
        names=z.namelist();need(len(names)==len(set(names)) and "AndroidManifest.xml" in names)
        dex=[n for n in names if re.fullmatch(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex",n)]
        need("classes.dex" in dex and len(dex)<=20 and sum(z.getinfo(n).file_size for n in dex)<=150*1024*1024)
        found={};provider=False;digests={}
        for n in dex:
            need(z.getinfo(n).file_size<=100*1024*1024)
            raw=z.read(n);defs,p=dex_classes(raw);need(not(set(found)&set(defs)))
            found.update(defs);provider=provider or p;digests[n]=hashlib.sha256(raw).hexdigest()
        return found,provider,digests
def manifest(p,package,target=None,require_record=False):
    raw=p.read_bytes();need(0<len(raw)<=262144 and b"<!DOCTYPE" not in raw.upper() and b"<!ENTITY" not in raw.upper())
    root=ET.fromstring(raw);need(root.tag=="manifest" and root.get("package")==package and root.get(ANDROID+"sharedUserId") is None)
    apps=root.findall("application");need(len(apps)==1)
    instruments=root.findall("instrumentation")
    if target is None:need(not instruments and apps[0].get(ANDROID+"allowBackup")=="false")
    else:need(len(instruments)==1 and instruments[0].get(ANDROID+"targetPackage")==target and instruments[0].get(ANDROID+"name")=="androidx.test.runner.AndroidJUnitRunner")
    permissions={n.get(ANDROID+"name") for n in root if n.tag.startswith("uses-permission")}
    need(not permissions.intersection({"android.permission.CAMERA","android.permission.POST_NOTIFICATIONS","android.permission.FOREGROUND_SERVICE",
         "android.permission.FOREGROUND_SERVICE_MICROPHONE","android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION","com.google.android.c2dm.permission.RECEIVE"}))
    if require_record:need("android.permission.RECORD_AUDIO" in permissions)
    lower=raw.lower();need(not any(x in lower for x in (b"com.google.firebase.messaging",b"com.google.android.c2dm",b"io.livekit")))
    return {"package":package,"targetPackage":target,"runner":"androidx.test.runner.AndroidJUnitRunner" if target else None,
            "recordAudioDeclared":"android.permission.RECORD_AUDIO" in permissions,"manifestSha256":digest(p)}
def verify():
    source,rid,temp,root,state,out=context()
    need(identity(root)==jread(state/"identity.json"))
    identity(out);need({p.name for p in out.iterdir()}==PAYLOAD and all(p.is_file() and not p.is_symlink() for p in out.iterdir()))
    for name,pin in PINS.items():need(digest(root/"native-kmp/qa/android/offline-audio-compile"/name)==pin)
    spec=[("app-debug.apk","app-manifest.xml",APP,None,None,True),
          ("audio-platform-debug-androidTest.apk","audio-test-manifest.xml",APP_TEST,APP,AUDIO,False),
          ("voice-permission-debug-androidTest.apk","voice-test-manifest.xml",COMMS_TEST,COMMS_TEST,VOICE,True)]
    artifacts={}
    for apk,m,pkg,target,fixture,record in spec:
        found,provider,dex=apk_classes(out/apk);need(not provider and set(found)==({fixture} if fixture else set()))
        info=manifest(out/m,pkg,target,record)
        info.update(apkSha256=digest(out/apk),apkBytes=(out/apk).stat().st_size,dexSha256=dex,
            fixtureClass=fixture.decode("ascii") if fixture else None,fixtureMethods=found.get(fixture,[]))
        artifacts[apk]=info
    need(len({v["apkSha256"] for v in artifacts.values()})==3)
    off=jread(out/"ordinary-off.json")
    need(off.get("scope")=="ordinary-android-compile-off" and off.get("apkSha256")==artifacts["app-debug.apk"]["apkSha256"] and
         off.get("manifestSha256")==artifacts["app-debug.apk"]["manifestSha256"] and off.get("resolutionSha256")==digest(out/"resolved.json") and
         off.get("manifestVerified") is True and all(off.get(k) is False for k in ("voiceSdkResolved","fcmSdkResolved","staging","providerConfig","appLaunchedByThisCheck")))
    jwrite(state/"verified.json",{"schema":"hypou-offline-audio-permission-compile-v1","source":source,"parent":BASE,"runId":rid,
        "runAttempt":"1","fixtureSourceSha256":PINS,"artifacts":artifacts,"ordinaryOffReceiptSha256":digest(out/"ordinary-off.json"),
        "compiled":True,"fixtureDefinedOnlyInExpectedTestApks":True,"exactJUnitMethodsDefined":True,"providerFlagsOff":True,"stagingOff":True,
        "knownProviderClassesAndManifestEntriesAbsent":True,"testDependencyResolutionProven":False,
        "emulator":False,"adb":False,"kvm":False,"appInstalled":False,"appLaunched":False,"testsExecuted":0,
        "microphoneUsed":False,"audioPlayed":False,"providerTested":False,"backendTested":False,"apkPublished":False})
def cleanup(compile_ok):
    source,rid,temp,root,state,out=context()
    need(state.is_dir() and not state.is_symlink())
    recorded=jread(state/"identity.json")
    need(identity(root)==recorded and root.parent==temp and shutil.rmtree.avoids_symlink_attacks)
    shutil.rmtree(root)
    need(not root.exists() and not root.is_symlink())
    verified=state/"verified.json"
    if not compile_ok: return
    receipt=jread(verified);need(receipt.get("compiled") is True and receipt.get("source")==source and receipt.get("runId")==rid)
    identity(out);need({p.name for p in out.iterdir()}==PAYLOAD and all(p.is_file() and not p.is_symlink() for p in out.iterdir()))
    need(set(receipt["artifacts"])=={"app-debug.apk","audio-platform-debug-androidTest.apk","voice-permission-debug-androidTest.apk"})
    for apk,facts in receipt["artifacts"].items():need(digest(out/apk)==facts["apkSha256"])
    for apk,m in (("app-debug.apk","app-manifest.xml"),("audio-platform-debug-androidTest.apk","audio-test-manifest.xml"),("voice-permission-debug-androidTest.apk","voice-test-manifest.xml")):
        need(digest(out/m)==receipt["artifacts"][apk]["manifestSha256"])
    need(digest(out/"ordinary-off.json")==receipt["ordinaryOffReceiptSha256"] and digest(out/"resolved.json")==jread(out/"ordinary-off.json")["resolutionSha256"])
    receipt["sourceOverlayRemoved"]=True;receipt["independentCleanupVerified"]=True
    jwrite(out/"compile-only.json",receipt)
    with (out/"SHA256SUMS.txt").open("x",encoding="ascii") as f:
        for name in sorted(PAYLOAD|{"compile-only.json"}):f.write(digest(out/name)+"  "+name+"\n")
if __name__=="__main__":
    need(len(sys.argv) in (2,3))
    if sys.argv[1]=="setup":need(len(sys.argv)==2);setup()
    elif sys.argv[1]=="verify":need(len(sys.argv)==2);verify()
    elif sys.argv[1]=="cleanup":need(len(sys.argv)==3 and sys.argv[2] in ("true","false"));cleanup(sys.argv[2]=="true")
    else:need(False)
