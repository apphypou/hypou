"""Actual compiled dormant local-camera manifest/resource gate. No app launch."""
import hashlib,json,os,re,sys,xml.etree.ElementTree as ET,zipfile
from pathlib import Path
A="{http://schemas.android.com/apk/res/android}"
PACKAGE="app.hypou.nativepreview"
PROVIDER="app.hypou.comms.HypouChatCameraFileProvider"
AUTHORITY=PACKAGE+".hypou.comms.camera"
RESOURCE="res/xml/hypou_chat_camera_paths.xml"
BRANCH="refs/heads/kmp-native/android-local-camera-unit-diagnostic"
PARENT="4953ebc565acffc945a1f100bf4188213e8bb2f4"
FORBIDDEN=frozenset("android.permission."+x for x in ("CAMERA","READ_EXTERNAL_STORAGE","WRITE_EXTERNAL_STORAGE","MANAGE_EXTERNAL_STORAGE","READ_MEDIA_IMAGES","READ_MEDIA_VIDEO","READ_MEDIA_AUDIO","READ_MEDIA_VISUAL_USER_SELECTED","POST_NOTIFICATIONS"))
CATEGORIES=frozenset(("INPUT","IDENTITY","RESOURCE_TABLE","MANIFEST_XML","MANIFEST_STRUCTURE","PERMISSIONS",
    "PROVIDER","METADATA_RESOURCE","PATHS_XML","PATHS_STRUCTURE","APK_RESOURCE","RECEIPT"))
class GateHeld(ValueError):
    def __init__(self,category):
        self.category=category if category in CATEGORIES else "INPUT"
def require(ok,category="INPUT"):
    if not ok:raise GateHeld(category)
def no_symlinks(p):return not any(q.is_symlink() for q in (p,*p.parents))
def digest(raw):return hashlib.sha256(raw).hexdigest()
def checked(p,limit):
    require(no_symlinks(p) and p.is_file() and 0<p.stat().st_size<=limit)
    b=p.read_bytes();require(0<len(b)<=limit);return b
def parse(raw):
    require(type(raw) is bytes and 0<len(raw)<=1_000_000 and b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw)
    return ET.fromstring(raw)
def exact_resource_table(raw):
    # AAPT2 35 PrintTable: package/type headers (2 spaces per indent),
    # resource fully resolved numeric ID + name; item value prints one
    # default file reference with literal path and XML type. No alias or
    # qualified alternative under the camera resource is admitted.
    require(type(raw) is bytes and 0<len(raw)<=8*1024*1024,"RESOURCE_TABLE")
    try:lines=raw.decode("utf-8","strict").split("\n")
    except UnicodeError:raise GateHeld("RESOURCE_TABLE")
    pkg=None;typ=None;target=[];ids={};pkg_hits=0;type_hits=0
    for i,line in enumerate(lines):
        if line.startswith("Package name="):
            head=re.fullmatch(r"Package name=([^ ]+) id=([0-9a-f]{2})",line)
            require(head is not None,"RESOURCE_TABLE")
            pkg=head.groups();typ=None
            if pkg[0]==PACKAGE:
                require(pkg[1]=="7f","RESOURCE_TABLE");pkg_hits+=1
        elif line.startswith("  type "):
            head=re.fullmatch(r"  type ([^ ]+) id=([0-9a-f]{2}) entryCount=([0-9]+)",line)
            require(pkg is not None and head is not None,"RESOURCE_TABLE")
            typ=head.groups()
            if pkg==(PACKAGE,"7f") and typ[0]=="xml":
                require(typ[1]!="00" and int(typ[2])>0,"RESOURCE_TABLE");type_hits+=1
        elif line.startswith("    resource "):
            head=re.fullmatch(r"    resource (0x[0-9a-f]{8}) ([^ ]+)(?: (.*))?",line)
            require(pkg is not None and typ is not None and head is not None,"RESOURCE_TABLE")
            rid,name,visibility=head.groups()
            ids[rid]=ids.get(rid,0)+1
            if name=="xml/hypou_chat_camera_paths":
                require(pkg==(PACKAGE,"7f") and typ[0]=="xml" and rid.startswith("0x7f"+typ[1]) and
                    visibility in (None,"PUBLIC","_PRIVATE_"),"RESOURCE_TABLE")
                values=[]
                for v in lines[i+1:]:
                    if not v.startswith("      "):break
                    values.append(v)
                    require(len(values)<=1,"RESOURCE_TABLE")
                require(values==["      () (file) res/xml/hypou_chat_camera_paths.xml type=XML"],"RESOURCE_TABLE")
                target.append(rid)
    require(pkg_hits==1 and type_hits==1 and len(target)==1 and ids[target[0]]==1,"RESOURCE_TABLE")
    return target[0]

def verified_manifest(raw,resource_id):
    try:root=parse(raw)
    except (GateHeld,ET.ParseError):raise GateHeld("MANIFEST_XML")
    require(root.tag=="manifest" and root.get("package")==PACKAGE,"MANIFEST_STRUCTURE")
    apps=root.findall("application");require(len(apps)==1,"MANIFEST_STRUCTURE")
    app=apps[0]
    require(app.get(A+"allowBackup")=="false" and app.get(A+"usesCleartextTraffic")=="false","MANIFEST_STRUCTURE")
    require(not any(e.get(A+"name") in FORBIDDEN for e in root if e.tag.startswith("uses-permission")),"PERMISSIONS")
    matches=[p for p in root.iter("provider") if p.get(A+"name")==PROVIDER or AUTHORITY in p.get(A+"authorities","").split(";")]
    require(len(matches)==1 and matches[0] in app.findall("provider"),"PROVIDER")
    p=matches[0]
    require(p.attrib=={A+"name":PROVIDER,A+"authorities":AUTHORITY,A+"exported":"false",A+"grantUriPermissions":"true"},"PROVIDER")
    children=list(p);require(len(children)==1 and children[0].tag=="meta-data" and len(children[0])==0,"PROVIDER")
    meta=children[0].attrib
    require(set(meta)=={A+"name",A+"resource"} and meta[A+"name"]=="android.support.FILE_PROVIDER_PATHS","METADATA_RESOURCE")
    # Actual apkanalyzer CLI calls decodeXml without resolver: local REFERENCE
    # is represented as @ref/0xNNNNNNNN. Admit only exact same APK table ID.
    # Name-based form also requires the same verified table (no arbitrary ID).
    require(re.fullmatch(r"0x7f[0-9a-f]{6}",resource_id) is not None,"RESOURCE_TABLE")
    if meta[A+"resource"] in ("@xml/hypou_chat_camera_paths","@app.hypou.nativepreview:xml/hypou_chat_camera_paths"):
        return "EXACT_NAMED_RESOURCE_TABLE"
    require(meta[A+"resource"]=="@ref/"+resource_id,"METADATA_RESOURCE")
    return "EXACT_ID_RESOURCE_TABLE"

def verified_paths(raw):
    try:root=parse(raw)
    except (GateHeld,ET.ParseError):raise GateHeld("PATHS_XML")
    require(root.tag=="paths" and root.attrib=={} and len(root)==1 and not (root.text or "").strip(),"PATHS_STRUCTURE")
    node=root[0]
    require(node.tag=="cache-path" and node.attrib=={"name":"camera-output","path":"hypou-comms-photo-capture-v1/"} and
        len(node)==0 and not (node.text or "").strip() and not (node.tail or "").strip(),"PATHS_STRUCTURE")
    return True
def apk_receipt(path):
    require(no_symlinks(path) and path.is_file() and 0<path.stat().st_size<=600*1024*1024,"APK_RESOURCE")
    with path.open("rb") as f:sha=hashlib.file_digest(f,"sha256").hexdigest()
    with zipfile.ZipFile(path) as z:
        entries=[i for i in z.infolist() if i.filename==RESOURCE]
        require(len(entries)==1 and not entries[0].is_dir() and 0<entries[0].file_size<=65536,"APK_RESOURCE")
        raw=z.read(entries[0]);require(0<len(raw)<=65536,"APK_RESOURCE")
    return sha,digest(raw)
def identity(env):
    src=env.get("GITHUB_SHA","");run=env.get("GITHUB_RUN_ID","")
    require(re.fullmatch("[0-9a-f]{40}",src) and src!=PARENT and re.fullmatch("[1-9][0-9]{0,20}",run) and
        env.get("GITHUB_REPOSITORY")=="apphypou/hypou" and env.get("GITHUB_RUN_ATTEMPT")=="1" and env.get("GITHUB_REF")==BRANCH,"IDENTITY")
    return {"schema":1,"scope":"optional-android-local-camera-compiled-only","source":src,"parent":PARENT,"runId":run,"runAttempt":"1",
        "diagnosticOnly":True,"ordinaryGateValidated":False,"provider":False,"production":False,"staging":False,"emulator":False,
        "physical":False,"cameraLaunched":False,"appLaunched":False,"uiActivated":False,"voiceVariantRuntimeValidated":False}
def main(argv):
    require(len(argv)==5)
    manifest,paths,table,apk,out=map(Path,argv)
    root=Path(os.environ["RUNNER_TEMP"])/"hypou-local-camera-unit-proof"
    require(root.is_absolute() and no_symlinks(root) and root.is_dir() and out==root/"camera-compiled.json" and not out.exists() and not out.is_symlink(),"RECEIPT")
    i=identity(os.environ);m=checked(manifest,1_000_000);p=checked(paths,65536);t=checked(table,8*1024*1024)
    rid=exact_resource_table(t)
    binding=verified_manifest(m,rid)
    require(verified_paths(p),"PATHS_STRUCTURE")
    try:app,resource=apk_receipt(apk)
    except (OSError,zipfile.BadZipFile,RuntimeError):raise GateHeld("APK_RESOURCE")
    j={**i,"manifestVerified":True,"pathsVerified":True,"narrowUriProviderVerified":True,"broadPermissionsAbsent":True,
        "apkSha256":app,"manifestXmlSha256":digest(m),"decodedPathsXmlSha256":digest(p),"binaryPathsEntrySha256":resource,
        "resourceTableVerified":True,"resourceBinding":binding,"resourceTableSha256":digest(t)}
    with out.open("x",encoding="utf-8") as f:json.dump(j,f,sort_keys=True,separators=(",",":"));f.write("\n")
    print("DORMANT_CAMERA_APK_MANIFEST_RESOURCE_VERIFIED")
    return 0
if __name__=="__main__":
    try:sys.exit(main(sys.argv[1:]))
    except GateHeld as e:
        print("HELD_CAMERA_COMPILED_GATE:"+e.category);sys.exit(2)
    except (ValueError,OSError,TypeError,AttributeError,KeyError,ET.ParseError,zipfile.BadZipFile):
        print("HELD_CAMERA_COMPILED_GATE:INPUT");sys.exit(2)
