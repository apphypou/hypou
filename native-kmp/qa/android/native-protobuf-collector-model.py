"""Pure synthetic model of selected Android15 tombstone protobuf projection.
No real tombstone, Android, network, process, files, or diagnostic execution."""
import itertools,re,datetime
MAX=8*1024*1024
class Held(Exception):pass
def ck(ok):
    if not ok:raise Held()
def var(n):
    ck(type(n) is int and n>=0 and n<1<<64)
    out=bytearray()
    while n>127:out.append((n&127)|128);n>>=7
    out.append(n);return bytes(out)
def readvar(b,i):
    start=i;n=0
    for sh in range(0,70,7):
        ck(i<len(b));x=b[i];i+=1;n|=(x&127)<<sh
        if x<128:
            ck(n<1<<64 and b[start:i]==var(n));return n,i
    raise Held()
def fields(b,schema,maxfields=4096):
    ck(type(b) is bytes and len(b)<=MAX)
    i=0;items=[]
    while i<len(b):
        ck(len(items)<maxfields);key,i=readvar(b,i);f,w=key>>3,key&7
        ck(f in schema and schema[f]==w)
        if w==0:v,i=readvar(b,i)
        elif w==2:n,i=readvar(b,i);ck(n<=len(b)-i);v=b[i:i+n];i+=n
        else:raise Held()
        items.append((f,v))
    return items
def one(fs,k):
    a=[v for f,v in fs if f==k];ck(len(a)==1);return a[0]
def many(fs,k):return [v for f,v in fs if f==k]
def singular(fs,keys):ck(all(len(many(fs,k))<=1 for k in keys))
def asc(b,lim):
    ck(type(b) is bytes and 0<len(b)<=lim and all(32<=x<=126 for x in b));return b.decode("ascii")
TOP={1:0,24:0,2:2,3:2,4:2,5:0,6:0,7:0,8:2,9:2,20:0,10:2,14:2,21:2,15:2,16:2,25:2,17:2,18:2,19:2,22:0,23:0,26:2}
SIGNAL={1:0,2:2,3:0,4:2,5:0,6:0,7:0,8:0,9:0,10:2}
THREAD={1:0,2:2,3:2,7:2,9:2,4:2,5:2,6:0,8:0}
FRAME={1:0,2:0,3:0,4:2,5:0,6:2,7:0,8:2}
PKG="app.hypou.comms.kmp.test"
NAMES={6:("SIGABRT","ABRT"),7:("SIGBUS","BUS"),11:("SIGSEGV","SEGV"),4:("SIGILL","ILL"),8:("SIGFPE","FPE")}
def cat(path):
    for regex,name in [(r"/apex/com\.android\.art/lib(64)?/libart\.so","ART"),(r"/apex/com\.android\.runtime/lib(64)?/bionic/libc\.so","LIBC"),(r"/system/lib(64)?/libhwui\.so","HWUI"),(r"/system/lib(64)?/libskia\.so","SKIA"),(r"/system/lib(64)?/lib(EGL|GLESv1_CM|GLESv2|GLESv3)\.so","GRAPHICS"),(r"/system/lib(64)?/libandroid_runtime\.so","ANDROID_RUNTIME")]:
        if re.fullmatch(regex,path):return name
    return "OTHER"
def project(b,pid,uid,ready=1699999999000,exit=1700000001000):
    t=fields(b,TOP);singular(t,set(TOP)-{9,21,15,16,25,17,18,19})
    stamp=asc(one(t,4),64);ck(re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{9}\+0000",stamp) is not None)
    ms=int(datetime.datetime.strptime(stamp[:26]+stamp[29:],"%Y-%m-%d %H:%M:%S.%f%z").timestamp()*1000);ck(ready<ms<=exit and exit-ms<=10000)
    ck(one(t,1)==3 and one(t,5)==pid and one(t,7)==uid and pid>0 and 10000<=uid<=19999)
    tid=one(t,6);ck(type(tid) is int and 0<tid<1<<31)
    ck(asc(one(t,9),64)==PKG)
    s=fields(one(t,10),SIGNAL,32);singular(s,SIGNAL)
    signal=one(s,1);label=asc(one(s,2),32);ck(signal in NAMES and NAMES[signal][0]==label)
    # proto3 default scalar code/name can be omitted. Unknown code is OTHER only
    # if field exists as model currently requires; absence is held for precision.
    code=one(s,3);code_name=asc(one(s,4),64)
    codecat="MAPERR" if signal==11 and (code,code_name)==(1,"SEGV_MAPERR") else "ACCERR" if signal==11 and (code,code_name)==(2,"SEGV_ACCERR") else "OTHER"
    if (signal==11 and code in (1,2)) or code_name in ("SEGV_MAPERR","SEGV_ACCERR"):ck(codecat!="OTHER")
    seen=set();target=None
    for entry in many(t,16):
        m=fields(entry,{1:0,2:2},2);k=one(m,1);ck(0<k<1<<31 and k not in seen);seen.add(k)
        if k==tid:target=one(m,2)
        else:one(m,2)
    ck(target is not None);th=fields(target,THREAD);singular(th,{1,2,6,8});ck(one(th,1)==tid)
    frames=many(th,4);ck(0<len(frames)<=256);classes=[]
    for f in frames:
        a=fields(f,FRAME,32);singular(a,FRAME)
        path=asc(one(a,6),512);classes.append(cat(path))
    return (NAMES[signal][1],codecat,*(classes[:3]+["NONE"]*3)[:3])
def v(k,x):return var(k<<3)+var(x)
def l(k,b):return var((k<<3)|2)+var(len(b))+b
pid,uid,tid=462,10462,467
paths=[b"/apex/com.android.art/lib64/libart.so",b"/apex/com.android.runtime/lib64/bionic/libc.so",b"/system/lib64/libhwui.so"]
sig=v(1,11)+l(2,b"SIGSEGV")+v(3,1)+l(4,b"SEGV_MAPERR")
fr=lambda p:l(4,l(6,p))
th=v(1,tid)+b"".join(map(fr,paths))
entry=lambda k,t:l(16,v(1,k)+l(2,t))
prefix=v(1,3)+l(4,b"2023-11-14 22:13:20.000000000+0000")+v(5,pid)+v(6,tid)+v(7,uid)+l(9,PKG.encode())
good=prefix+l(10,sig)+entry(tid,th)
assert project(good,pid,uid)==("SEGV","MAPERR","ART","LIBC","HWUI")
assert project(good+l(17,b"raw-memory"),pid,uid)==("SEGV","MAPERR","ART","LIBC","HWUI")
assert project(prefix+l(10,sig)+entry(tid,v(1,tid)+fr(b"/other/lib.so")),pid,uid)==("SEGV","MAPERR","OTHER","NONE","NONE")
bad=[
 b"",good[:-1],good+b"\x00",good+v(27,1),good+v(5,pid),good+v(6,tid),good+v(7,uid),
 good+l(9,PKG.encode()),good+l(10,sig),good+entry(tid,th),good+v(9,1),
 prefix+l(10,sig)+entry(tid+1,th),prefix+l(10,sig)+entry(tid,v(1,tid+1)+fr(paths[0])),
 prefix+l(10,sig)+entry(tid,v(1,tid)),prefix+l(10,sig)+entry(tid,v(1,tid)+fr(b"")),
 prefix+l(10,sig)+entry(tid,v(1,tid)+fr(b"x"*513)),prefix+l(10,sig)+entry(tid,v(1,tid)+fr(b"bad\nline")),
 prefix+l(10,sig)+entry(tid,v(1,tid)+fr(paths[0])*257),
 prefix+l(10,v(1,11)+l(2,b"SIGABRT")+v(3,1)+l(4,b"SEGV_MAPERR"))+entry(tid,th),
 prefix+l(10,v(1,11)+l(2,b"SIGSEGV")+v(3,1)+l(4,b"SEGV_ACCERR"))+entry(tid,th),
 prefix+l(10,v(1,6)+l(2,b"SIGABRT")+v(3,1)+l(4,b"SEGV_MAPERR"))+entry(tid,th),prefix+l(10,sig+v(1,11))+entry(tid,th),prefix+l(10,sig)+entry(tid,th+v(1,tid)),
 prefix+l(10,sig)+entry(tid,v(1,tid)+l(4,l(6,paths[0])+l(6,paths[1]))),
 prefix+l(10,sig)+entry(tid,v(1,tid)+l(4,v(6,1))),
 b"\xa8\x00"+good[1:],good+bytes([0x82,0x01,0xff,0xff,0xff,0x7f]),
 good+b"\xff"*11,good+b"x"*MAX,good+l(4,b"2023-11-14 22:13:20.000000000+0000")
]
for b in bad:
    try:project(b,pid,uid)
    except Held:continue
    raise AssertionError("negative accepted")
for pp,uu in [(pid+1,uid),(pid,uid+1),(0,uid),(pid,0)]:
    try:project(good,pp,uu)
    except Held:continue
    raise AssertionError("identity accepted")
for ready,exit in [(1700000000000,1700000001000),(1699999999000,1699999999999),(1699999999000,1700000010001)]:
    try:project(good,pid,uid,ready,exit)
    except Held:continue
    raise AssertionError("time accepted")
print("synthetic selected-wire projection: 3 positive, "+str(len(bad)+7)+" negative; no actual Android/tombstone")
# Independent bounded synthetic family model. Reuse old projection unchanged.
def abort_family(b):
    category=project(b,pid,uid);f=many(fields(b,TOP),14)
    if category[:4]!=("ABRT","OTHER","LIBC","ART") or len(f)!=1:return "UNKNOWN_HELD"
    value=f[0]
    if not 0<len(value)<=16384 or b"\x00" in value:return "UNKNOWN_HELD"
    try:value.decode("utf-8","strict")
    except UnicodeError:return "UNKNOWN_HELD"
    for prefix,family in [(b"JNI DETECTED ERROR IN APPLICATION: ","JNI_DETECTED"),(b"Check failed: ","CHECK_FAILED")]:
        if len(value)>len(prefix) and value.startswith(prefix):return family
    return "UNKNOWN_HELD"
asig=v(1,6)+l(2,b"SIGABRT")+v(3,0)+l(4,b"SI_USER")
ab=prefix+l(10,asig)+entry(tid,v(1,tid)+fr(paths[1])+fr(paths[0])+fr(b"other"))
j=b"JNI DETECTED ERROR IN APPLICATION: ";c=b"Check failed: "
for value,family in [(j+b"fixture","JNI_DETECTED"),(c+b"fixture","CHECK_FAILED"),(c+"é😀".encode(),"CHECK_FAILED"),(c+b"A"*(16384-len(c)),"CHECK_FAILED")]:
    ck(project(ab+l(14,value),pid,uid)==("ABRT","OTHER","LIBC","ART","OTHER"));ck(abort_family(ab+l(14,value))==family)
held=[b"",j,c,b"prefix "+j+b"fixture",b"check failed: fixture",j+b"\x00",j+b"\xc0\x80",j+b"\xe0\x80\x80",j+b"\xed\xa0\x80",j+b"\xf4\x90\x80\x80",j+b"\xc2",c+b"A"*(16385-len(c))]
for value in held:
    ck(project(ab+l(14,value),pid,uid)==("ABRT","OTHER","LIBC","ART","OTHER"));ck(abort_family(ab+l(14,value))=="UNKNOWN_HELD")
ck(abort_family(ab)=="UNKNOWN_HELD")
ck(abort_family(good+l(14,j+b"fixture"))=="UNKNOWN_HELD")
ck(abort_family(prefix+l(10,asig)+entry(tid,th)+l(14,c+b"fixture"))=="UNKNOWN_HELD")
for malformed in (ab+l(14,j+b"fixture")+l(14,c+b"fixture"),ab+v(14,1),(ab+l(14,j+b"fixture"))[:-1]):
    try:abort_family(malformed)
    except Held:pass
    else:raise Held()
print("abort family wire model: 4 positive / 15 unknown / 3 malformed, no raw evidence")

# Actual immutable helper loaded source only; no APK/device/ADB action.
import runpy,subprocess
h=runpy.run_path("qa/android/native-protobuf-collector.py",run_name="_native_model")
a,b=h["scripts"]("0123456789abcdef"*2)
for source in (a,b):subprocess.run(["bash","-n"],input=source,text=True,check=True)
assert a.count("am instrument")==1 and b.count("am instrument")==1
assert a.count(",".join(h["LEGACY9"]))==1 and b.count(h["COLLECTOR"])==1
assert h["valid_category"](b"COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI\n")=="SEGV:MAPERR:ART:LIBC:HWUI"
assert h["valid_category"](b"COLLECTOR=ABRT:OTHER:OTHER:NONE:NONE\n")=="ABRT:OTHER:OTHER:NONE:NONE"
for payload in (b"",b"COLLECTOR_HELD\n",b"COLLECTOR=ABRT:MAPERR:ART:LIBC:HWUI\n",b"COLLECTOR=SEGV:MAPERR:ART:NONE:LIBC\n",b"COLLECTOR=SEGV:MAPERR:/raw:LIBC:HWUI\n",b"COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI\nother\n",b"COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI",b"COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI\n"*5):
    assert h["valid_category"](payload) is None
print("fixed guest script syntax and category gate: 2 positive / 8 deny")
vp=h["valid_projection"]
for label in ("JNI_DETECTED","CHECK_FAILED","UNKNOWN_HELD"):
    ck(vp(("COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:"+label+"\n").encode())==("ABRT:OTHER:LIBC:ART:OTHER",label))
ck(vp(b"COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI:UNKNOWN_HELD\n")==("SEGV:MAPERR:ART:LIBC:HWUI","UNKNOWN_HELD"))
for raw in [b"",b"COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER\n",b"COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:UNKNOWN\n",b"COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:/raw\n",b"COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI:JNI_DETECTED\n",b"COLLECTOR=ABRT:OTHER:ART:LIBC:OTHER:CHECK_FAILED\n",b"COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:JNI_DETECTED\nextra\n",b"COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:JNI_DETECTED",b"COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:JNI_DETECTED\n"*2]:
    ck(vp(raw) is None)
print("fixed optional family envelope: 4 positive / 9 deny")

# Strict guest egress model: no raw has left the synthetic fixture.
start=b.index("| awk '\n  BEGIN{cl=")+len("| awk '")
end=b.index("'\n) || fixed=COLLECTOR_HELD",start)
awk=b[start:end]
cls,method=h["COLLECTOR"].split("#")
def status(code,stream):
    return "\n".join(("INSTRUMENTATION_STATUS: class="+cls,"INSTRUMENTATION_STATUS: test="+method,
        "INSTRUMENTATION_STATUS: numtests=1","INSTRUMENTATION_STATUS: current=1",
        "INSTRUMENTATION_STATUS: id=AndroidJUnitRunner","INSTRUMENTATION_STATUS: stream="+stream,
        "INSTRUMENTATION_STATUS_CODE: "+str(code)))+"\n"
projection="INSTRUMENTATION_STATUS: hypouNativeProjection=SEGV:MAPERR:ART:LIBC:HWUI:UNKNOWN_HELD\nINSTRUMENTATION_STATUS_CODE: 71\n"
tail="INSTRUMENTATION_RESULT: stream=\nTime: 0.1\nOK (1 test)\nINSTRUMENTATION_CODE: -1\n__HYPOU_NATIVE_COLLECTOR_END__\n"
good=status(1,"")+projection+status(0,".")+tail
def runawk(x):
    r=subprocess.run(["awk",awk],input=x,text=True,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,check=True)
    return r.stdout
ck(runawk(good)=="COLLECTOR=SEGV:MAPERR:ART:LIBC:HWUI:UNKNOWN_HELD\n")
for label in ("JNI_DETECTED","CHECK_FAILED","UNKNOWN_HELD"):
    changed=good.replace("SEGV:MAPERR:ART:LIBC:HWUI:UNKNOWN_HELD","ABRT:OTHER:LIBC:ART:OTHER:"+label)
    ck(runawk(changed)=="COLLECTOR=ABRT:OTHER:LIBC:ART:OTHER:"+label+"\n")
for changed in [good.replace("UNKNOWN_HELD","JNI_DETECTED"),good.replace("UNKNOWN_HELD","CHECK_FAILED"),good.replace(":UNKNOWN_HELD",""),good.replace("UNKNOWN_HELD","/raw"),good.replace("UNKNOWN_HELD","JNI_DETECTED:CHECK_FAILED")]:
    ck(runawk(changed)=="COLLECTOR_HELD\n")
print("fixed family AWK: 4 positive / 5 deny")
for malformed in (good.replace(projection,""),good.replace(projection,projection*2),good.replace("MAPERR","unknown"),
        good.replace("SEGV:MAPERR","ABRT:MAPERR"),good.replace("LIBC:HWUI","NONE:HWUI"),
        good.replace("INSTRUMENTATION_STATUS_CODE: 71","INSTRUMENTATION_STATUS_CODE: 0"),
        good.replace("INSTRUMENTATION_CODE: -1","INSTRUMENTATION_CODE: 0"),good.replace("__HYPOU_NATIVE_COLLECTOR_END__\n",""),
        good+"another line\n",good.replace("Time: 0.1","untrusted detail"),good.replace("OK (1 test)","OK (2 tests)"),
        good.replace("INSTRUMENTATION_STATUS: test="+method,"INSTRUMENTATION_STATUS: test=other")):
    assert runawk(malformed)=="COLLECTOR_HELD\n"
start=a.index("| awk '\n    { bytes")+len("| awk '")
end=a.index("'\n) || fixed=FIRST_HELD",start)
firstawk=a[start:end]
def firstfixture(x):
    return subprocess.run(["awk",firstawk],input=x,text=True,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,check=True).stdout
assert firstfixture("fixture\n__HYPOU_NATIVE_FIRST_END_0__\n")=="FIRST_RETURNED\n"
assert firstfixture("fixture\n__HYPOU_NATIVE_FIRST_END_1__\n")=="FIRST_RETURNED\n"
for x in ("fixture\n","__HYPOU_NATIVE_FIRST_END_124__\n","__HYPOU_NATIVE_FIRST_END_137__\n",
          "__HYPOU_NATIVE_FIRST_END_0__\nextra\n","__HYPOU_NATIVE_FIRST_END_0__\n"*2,"x"*65536+"\n__HYPOU_NATIVE_FIRST_END_0__\n"):
    assert firstfixture(x)=="FIRST_HELD\n"
print("fixed guest AWK synthetic: 3 positive / 18 deny")
