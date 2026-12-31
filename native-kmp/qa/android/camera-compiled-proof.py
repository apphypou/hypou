"""Actual compiled dormant local-camera manifest/resource gate. No app launch."""
import hashlib,json,os,re,sys,xml.etree.ElementTree as ET,zipfile
from pathlib import Path
A="{http://schemas.android.com/apk/res/android}"
PACKAGE="app.hypou.nativepreview"
PROVIDER="app.hypou.comms.HypouChatCameraFileProvider"
AUTHORITY=PACKAGE+".hypou.comms.camera"
RESOURCE="res/xml/hypou_chat_camera_paths.xml"
BRANCH="refs/heads/kmp-native/android-local-camera-unit-diagnostic"
PARENT="f21b48020fb49d128759868a9dbc52825f9ebfa3"
FORBIDDEN=frozenset("android.permission."+x for x in ("CAMERA","READ_EXTERNAL_STORAGE","WRITE_EXTERNAL_STORAGE","MANAGE_EXTERNAL_STORAGE","READ_MEDIA_IMAGES","READ_MEDIA_VIDEO","READ_MEDIA_AUDIO","READ_MEDIA_VISUAL_USER_SELECTED","POST_NOTIFICATIONS"))
def require(ok):
    if not ok:raise ValueError("camera compiled gate held")
def no_symlinks(p):return not any(q.is_symlink() for q in (p,*p.parents))
def digest(raw):return hashlib.sha256(raw).hexdigest()
def checked(p,limit):
    require(no_symlinks(p) and p.is_file() and 0<p.stat().st_size<=limit)
    b=p.read_bytes();require(0<len(b)<=limit);return b
def parse(raw):
    require(type(raw) is bytes and 0<len(raw)<=1_000_000 and b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
    return ET.fromstring(raw)
def verified_manifest(raw):
    root=parse(raw);require(root.tag=="manifest" and root.get("package")==PACKAGE)
    apps=root.findall("application");require(len(apps)==1)
    app=apps[0]
    require(app.get(A+"allowBackup")=="false" and app.get(A+"usesCleartextTraffic")=="false")
    require(not any(e.get(A+"name") in FORBIDDEN for e in root if e.tag.startswith("uses-permission")))
    matches=[p for p in root.iter("provider") if p.get(A+"name")==PROVIDER or AUTHORITY in p.get(A+"authorities","").split(";")]
    require(len(matches)==1 and matches[0] in app.findall("provider"))
    p=matches[0]
    require(p.attrib=={A+"name":PROVIDER,A+"authorities":AUTHORITY,A+"exported":"false",A+"grantUriPermissions":"true"})
    children=list(p);require(len(children)==1 and children[0].tag=="meta-data" and len(children[0])==0)
    meta=children[0].attrib
    require(set(meta)=={A+"name",A+"resource"} and meta[A+"name"]=="android.support.FILE_PROVIDER_PATHS" and
        meta[A+"resource"] in ("@xml/hypou_chat_camera_paths","@app.hypou.nativepreview:xml/hypou_chat_camera_paths"))
    return True
def verified_paths(raw):
    root=parse(raw)
    require(root.tag=="paths" and root.attrib=={} and len(root)==1 and not (root.text or "").strip())
    node=root[0]
    require(node.tag=="cache-path" and node.attrib=={"name":"camera-output","path":"hypou-comms-photo-capture-v1/"} and
        len(node)==0 and not (node.text or "").strip() and not (node.tail or "").strip())
    return True
def apk_receipt(path):
    require(no_symlinks(path) and path.is_file() and 0<path.stat().st_size<=600*1024*1024)
    with path.open("rb") as f:sha=hashlib.file_digest(f,"sha256").hexdigest()
    with zipfile.ZipFile(path) as z:
        entries=[i for i in z.infolist() if i.filename==RESOURCE]
        require(len(entries)==1 and not entries[0].is_dir() and 0<entries[0].file_size<=65536)
        raw=z.read(entries[0]);require(0<len(raw)<=65536)
    return sha,digest(raw)
def identity(env):
    src=env.get("GITHUB_SHA","");run=env.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",src) and src!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",run) and
        env.get("GITHUB_REPOSITORY")=="apphypou/hypou" and env.get("GITHUB_RUN_ATTEMPT")=="1" and env.get("GITHUB_REF")==BRANCH)
    return {"schema":1,"scope":"optional-android-local-camera-compiled-only","source":src,"parent":PARENT,"runId":run,"runAttempt":"1",
        "diagnosticOnly":True,"ordinaryGateValidated":False,"provider":False,"production":False,"staging":False,"emulator":False,
        "physical":False,"cameraLaunched":False,"appLaunched":False,"uiActivated":False,"voiceVariantRuntimeValidated":False}
def main(argv):
    require(len(argv)==4)
    manifest,paths,apk,out=map(Path,argv)
    root=Path(os.environ["RUNNER_TEMP"])/"hypou-local-camera-unit-proof"
    require(root.is_absolute() and no_symlinks(root) and root.is_dir() and out==root/"camera-compiled.json" and not out.exists() and not out.is_symlink())
    i=identity(os.environ);m=checked(manifest,1_000_000);p=checked(paths,65536)
    require(verified_manifest(m) and verified_paths(p))
    app,resource=apk_receipt(apk)
    j={**i,"manifestVerified":True,"pathsVerified":True,"narrowUriProviderVerified":True,"broadPermissionsAbsent":True,
        "apkSha256":app,"manifestXmlSha256":digest(m),"decodedPathsXmlSha256":digest(p),"binaryPathsEntrySha256":resource}
    with out.open("x",encoding="utf-8") as f:json.dump(j,f,sort_keys=True,separators=(",",":"));f.write("\n")
    print("DORMANT_CAMERA_APK_MANIFEST_RESOURCE_VERIFIED")
    return 0
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except (ValueError,OSError,TypeError,AttributeError,KeyError,ET.ParseError,zipfile.BadZipFile):
        print("HELD_CAMERA_COMPILED_GATE");sys.exit(2)
