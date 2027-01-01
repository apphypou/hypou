"""HELD pure projection of SDK35 AAPT2 resource and compiled XML textual dumps.
Synthetic tests only; no CLI or production activation. Fail closed on schema drift.
"""
from dataclasses import dataclass
from hashlib import sha256, sha1
import io, re, runpy
from xml.etree import ElementTree as ET
from pathlib import PurePosixPath, Path
from zipfile import ZipFile
from stat import S_IFMT, S_IFLNK

PKG = "app.hypou.nativepreview"
NS = "http://schemas.android.com/apk/res/android"
DENSITY = dict(zip(("mdpi","hdpi","xhdpi","xxhdpi","xxxhdpi"), (48,72,96,144,192)))
ICON="mipmap/ic_launcher"
ROUND=ICON+"_round"
FORE=ICON+"_foreground"
WRAP="drawable/ic_launcher_adaptive_foreground"
BG="color/ic_launcher_background"
NAMES={ICON,ROUND,FORE,WRAP,BG}
# Framework public-final.xml attr IDs, not generated app IDs.
ATTRS={"icon":"01010002","roundIcon":"0101052c","drawable":"01010199","inset":"010104b5"}
MAX_TEXT=16*1024*1024
@dataclass
class Entry:
    rid:str
    values:dict

def need(v):
    if not v: raise ValueError("launcher closure rejected")

def lines(s):
    need(type(s) is str and 0<len(s)<=MAX_TEXT)
    need(not any((ord(c)<32 and c!="\n") or 127<=ord(c)<=159 or c in "\u2028\u2029" for c in s))
    return s.split("\n")

def table(s):
    package=None; typ=None; p_id=None; t_id=None
    selected=None; disabled=False; got={}; ids=set(); pkgs=set()
    for ln in lines(s):
        if not ln: continue
        if ln.lstrip().startswith("resource ") and any(re.search(r"\b"+re.escape(name)+r"(?:\s|$)",ln) for name in NAMES):
            need(ln.startswith("    resource "))
        if ln.startswith("Package name="):
            m=re.fullmatch(r"Package name=([A-Za-z0-9_.]+) id=([0-9a-f]{2})",ln)
            need(m); package,p_id=m.groups();need(package not in pkgs);pkgs.add(package)
            typ=None; selected=None; continue
        if ln.startswith("  type "):
            m=re.fullmatch(r"  type ([a-zA-Z0-9_^]+) id=([0-9a-f]{2}) entryCount=([0-9]+)",ln)
            need(m and package);typ,t_id,_=m.groups();selected=None;continue
        if ln.startswith("    resource "):
            m=re.fullmatch(r"    resource 0x([0-9a-f]{8}) ([a-zA-Z0-9_^]+/[A-Za-z0-9_.$]+)(.*)",ln)
            if m is None:
                # Other namespaces with mangled names are irrelevant, never
                # accept a target heading which cannot be parsed exactly.
                need(not any(x in ln for x in NAMES));selected=None;continue
            rid,name,flags=m.groups();need(package and typ and name.split("/")[0]==typ)
            # IDs shared by another resource invalidate the same-run map.
            if package==PKG:
                need(rid.startswith(p_id+t_id) and rid not in ids);ids.add(rid)
            selected=None;disabled=False
            if name in NAMES:
                need(package==PKG and p_id=="7f" and name not in got and flags in (""," PUBLIC"," _PRIVATE_"))
                selected=Entry(rid,{});got[name]=selected
            continue
        if selected is not None:
            if ln=="      Flag disabled values:":
                need(not disabled);disabled=True;continue
            m=re.fullmatch(r"      \(([^()]*)\) (.+)",ln)
            need(m and not disabled);q,value=m.groups();need(q not in selected.values)
            selected.values[q]=value
    need(set(got)==NAMES and len({v.rid for v in got.values()})==5)
    out={}
    for name,entry in got.items():
        want=set(DENSITY) if name in {ICON,ROUND,FORE} else {"default"}
        if name in {ICON,ROUND}:want|={"anydpi-v26"}
        # ConfigDescription::to_string delegates ResTable_config::toString,
        # which emits the empty string when all qualifiers are unset.
        norm={}
        for q,val in entry.values.items():
            nq="default" if q=="" else q
            need(q!="default" and nq not in norm);norm[nq]=val
        need(set(norm)==want)
        for q,val in norm.items():
            if name==BG:need(val=="#ff000000");continue
            kind="PNG" if q in DENSITY else "XML"
            m=re.fullmatch(r"\(file\) (res/[A-Za-z0-9_./-]+\."+kind.lower()+r") type="+kind,val)
            need(m);path=m.group(1);need(PurePosixPath(path).as_posix()==path and ".." not in PurePosixPath(path).parts)
            out[(name,q)]=path
    return {k:v.rid for k,v in got.items()},out

@dataclass
class E:
    name:str
    indent:int
    parent:object
    attrs:dict
    children:list

def xtree(s):
    stack=[]; root=None; nss=[]
    for ln in lines(s):
        if not ln: continue
        indent=len(ln)-len(ln.lstrip(" "));need(indent%2==0);t=ln[indent:]
        n=re.fullmatch(r"N: ([A-Za-z0-9_]+)=([^ ]+) \(line=[0-9]+\)",t)
        if n:
            # For these four documents all namespace declarations precede
            # root; unsupported nested namespace format is held, not guessed.
            need(root is None and indent==2*len(nss) and n.group(1) not in {p for p,u in nss});nss.append(n.groups());continue
        m=re.fullmatch(r"E: ([A-Za-z0-9_-]+) \(line=[0-9]+\)",t)
        if m:
            while stack and stack[-1].indent>=indent:stack.pop()
            par=stack[-1] if stack else None
            node=E(m.group(1),indent,par,{},[])
            if par is None:
                need(root is None and indent==2*len(nss));root=node
            else:
                need(indent==par.indent+4);par.children.append(node)
            stack.append(node);continue
        a=re.fullmatch(r"A: (.+?)(?:\(0x([0-9a-f]{8})\))?=(.*)",t)
        need(a and stack and indent==stack[-1].indent+2)
        key,aid,value=a.groups();need(key not in stack[-1].attrs)
        stack[-1].attrs[key]=(aid,value)
    need(root is not None and nss.count(("android",NS))==1)
    return root,nss

def attr(node,k,ref=None,fraction=False):
    v=node.attrs.get(NS+":"+k);need(v is not None and v[0]==ATTRS[k])
    val=v[1]
    n=re.fullmatch(r"([^ ]+)(?: \(Raw: \"[^\"]*\"\))?",val)
    need(n);raw=n.group(1)
    if fraction:
        # AOSP ComplexToString returns fractional scalar (0.18), then '%'.
        need(raw=="0.180000%")
    else:need(raw=="@0x"+ref)

def verify_xml(ids,manifest,adaptive,round_adaptive,inset):
    m,_=xtree(manifest);need(m.name=="manifest")
    apps=[x for x in m.children if x.name=="application"];need(len(apps)==1)
    nodes=[m]; found=[]
    while nodes:
        node=nodes.pop()
        if node.name=="application":found.append(node)
        nodes.extend(node.children)
    app=apps[0];need(len(found)==1 and found[0] is app)
    attr(app,"icon",ids[ICON]);attr(app,"roundIcon",ids[ROUND])
    def no_override(x):
        need(not any(k in x.attrs for k in (NS+":icon",NS+":roundIcon")))
        for c in x.children:no_override(c)
    for child in app.children:no_override(child)
    for doc in (adaptive,round_adaptive):
        a,ns=xtree(doc)
        need(ns==[("android",NS)] and a.name=="adaptive-icon" and not a.attrs and [c.name for c in a.children]==["background","foreground"])
        for child,ref in zip(a.children,[BG,WRAP]):
            need(not child.children and len(child.attrs)==1);attr(child,"drawable",ids[ref])
    f,ns=xtree(inset);need(ns==[("android",NS)] and f.name=="inset" and not f.children and len(f.attrs)==2)
    attr(f,"drawable",ids[FORE]);attr(f,"inset",fraction=True)

def manifest_projection(xml,ids):
    # Orthogonal apkanalyzer manifest structure; reject app-name mismatches,
    # duplicate app nodes or generated IDs not tied to resource table.
    m=ET.fromstring(xml);need(m.tag=="manifest" and m.attrib.get("package")==PKG)
    app=m.findall("application");all_apps=list(m.iter("application"))
    need(len(app)==len(all_apps)==1 and app[0] is all_apps[0])
    for k,n in [("icon",ICON),("roundIcon",ROUND)]:
        need(app[0].attrib.get("{"+NS+"}"+k) in {"@"+n,"@"+PKG+":"+n,"@0x"+ids[n],"@ref/0x"+ids[n]})
    for c in app[0].iter():
        if c is not app[0]:need(not any("{"+NS+"}"+k in c.attrib for k in ("icon","roundIcon")))

# Separately pinned reviewed standard-library decoder. No Pillow install.
pixels=runpy.run_path(str(Path(__file__).with_name("hypou-launcher-png-samples-held.py")),run_name="_launcher_png")["pixels"]

def verify_pixels(files,source,read_source,read_apk):
    # Source index itself must be frozen/checked separately. The caller binds
    # actual bytes to its immutable Git tuple; here also check expected SHA.
    pngs=[a for a in source if a.get("kind")=="PNG"];need(len(pngs)==15)
    keys=set()
    for a in pngs:
        m=re.fullmatch(r"native-kmp/androidApp/src/main/res/mipmap-([^/]+)/([a-z_]+)\.png",a["path"]);need(m)
        q,n=m.groups();name="mipmap/"+n;k=(name,q);need(k in files and k not in keys);keys.add(k)
        expected=DENSITY[q]*3//2 if name==FORE else DENSITY[q]
        need(a["dimensions"]==[expected,expected]);s=read_source(a["path"])
        need(sha256(s).hexdigest()==a["sha256"] and len(s)==a["bytes"])
        need(sha1(b"blob "+str(len(s)).encode()+b"\0"+s).hexdigest()==a["gitBlob"])
        need(pixels(s,expected)==pixels(read_apk(files[k]),expected))
    need(keys=={(n,d) for n in (ICON,ROUND,FORE) for d in DENSITY})

def verify_zip_members(apk_bytes,expected_apk_sha,paths):
    # No extraction. Actual CLI call and bound descriptor/pre/post APK SHA
    # checks performed by later reviewed runner, not this pure module.
    need(type(apk_bytes) is bytes and len(apk_bytes)<=100_000_000)
    need(re.fullmatch("[0-9a-f]{64}",expected_apk_sha) is not None and sha256(apk_bytes).hexdigest()==expected_apk_sha)
    requested=set(paths)|{"AndroidManifest.xml","resources.arsc"}
    with ZipFile(io.BytesIO(apk_bytes)) as z:
        info=z.infolist(); names=[x.filename for x in info];need(len(set(names))==len(names))
        byname={x.filename:x for x in info};need(requested<=set(byname))
        for name in requested:
            i=byname[name]
            need(not i.is_dir() and not i.flag_bits&1 and S_IFMT(i.external_attr>>16)!=S_IFLNK)
            maxsize=16*1024*1024 if name=="resources.arsc" else 1_000_000
            need(0<i.file_size<=maxsize)
            b=z.read(i);need(len(b)==i.file_size)
            if name.endswith(".xml"):
                # ResChunk_header: XML root type=3/headerSize=8/size.
                need(len(b)>=8 and b[:4]==b"\x03\x00\x08\x00" and int.from_bytes(b[4:8],"little")==len(b))
            elif name=="resources.arsc":
                need(len(b)>=12 and b[:4]==b"\x02\x00\x0c\x00" and int.from_bytes(b[4:8],"little")==len(b))
    return True
