"""Held J78 strict ordinal 200–201 model. Not activated by source or local signatures alone.
Requires matching actual receipt 199 and reviewed immutable source control.
"""
import hashlib,os,stat
from pathlib import Path
import j61_control as old
import j78_capture_held as c
import j78_handoff_digest_held as hd
import j79_handoff201_held as hd79
import j78_200_201_held as p
ck=hd.ck
def read_source(root,i):
 pin=p.pin(i);base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/pin[1];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==pin[2])
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,pin[2]));raw=stream.read(pin[2]+1)
 ck(len(raw)==pin[2]);p.admit(i,raw);return raw
def local_mark(s,i,k):
 ck(type(i)is int and i in (200,201)and k in ("source","commit"))
 v=("J78:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 obs=c.label_trace();out=["J78:199:package"]+["J78:199:base:"+v for v in obs]+["J78:199:digest_verified"]
 for i in (200,201):
  pre="J78:"+str(i)+":"
  out.extend([pre+"package_pre",pre+"source_admission"]+[pre+"pre:"+v for v in obs]+[pre+"pre_equal",pre+"source_possible",pre+"source_ack"]+[pre+"post:"+v for v in obs]+[pre+"typed_and_full_delta",pre+"post_verified",pre+"commit_possible",pre+"commit_ack",pre+"package_post"]+[pre+"fresh:"+v for v in obs]+[pre+"fresh_verified",pre+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,stamp,md5,pair,media,cleanup,avatar,bucket,emit):
 stamp=hd.validate_hex(stamp);c.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,st,ro,prefix):
  return c.capture(s,st,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J78:199:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);base=read_fr(s,199,True,"J78:199:base:");hd.verify(base,stamp);s.write(b"ROLLBACK;\n");s.finish()
 say("J78:199:digest_verified");last=199
 for i in (200,201):
  ck(last+1==i);pr="J78:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_admission");raw=read(root,i);payload=p.admit(i,raw);ck(payload!=raw and payload.endswith(b"\n"))
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
   before=read_fr(s,last,False,pr+"pre:");say(pr+"pre_equal");ck(before==base)
   say(pr+"source_possible");s.write(payload);local_mark(s,i,"source");say(pr+"source_ack")
   after=read_fr(s,i,False,pr+"post:");say(pr+"typed_and_full_delta");ck(c.delta(i,before,after));say(pr+"post_verified");ck(probe()==pkg)
   say(pr+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(pr+"commit_ack");s.finish()
  say(pr+"package_post");ck(probe()==pkg)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=read_fr(s,i,True,pr+"fresh:");ck(fresh==after);s.write(b"ROLLBACK;\n");s.finish()
  say(pr+"fresh_verified");say(pr+"done");last=i;base=fresh
 ck(pos==len(plan)and last==201);return ((200,201),pair,media,cleanup,avatar,bucket),base
# The root independently measured the official ZIP and all 15 members, then
# approved only this exact predecessor. That historical evidence is not a
# substitute for the same-run sealed bridge and the pre-200 fresh DB capture.
ACTUAL199=("64e1ed537cee845e24bc82897717f209758b3bb1",53199174659,164742081269,18425524951,52813,"1cefeeaf9782ffc274165aaf23519a2b815a4ae12512d4625c3e4d9e37c7d7f0",18792,"63823ebd9e27e9f07a253b3dfbb9598dad15275cb3157c4c3fdf20a371c5bd01")
def run(root,cid,work,stamp,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(predecessor)is tuple and len(predecessor)==len(ACTUAL199) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL199)))
  root=Path(root).resolve(strict=True);hd.validate_hex(stamp);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(6,raw)==len(raw))
  conn=lambda:j59.Session(cid,work);probe=lambda:ext.package(cid,work)
  out,base=sequence(root,read_source,conn,probe,stamp,md5,pair,media,cleanup,avatar,bucket,emit)
  tags79=handoff_labels();pos=0
  def note(v):
   nonlocal pos
   ck(pos<len(tags79)and tags79[pos]==v);b=v.encode("ascii")+b"\n";ck(os.write(7,b)==len(b));pos+=1
  note("J79:201:handoff:package");pkg=probe();ck(pkg==base[-1])
  with conn()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
   fresh=c.capture(s,201,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:note("J79:201:handoff:"+v))
   ck(fresh==base);seal=hd79.fingerprint(fresh);s.write(b"ROLLBACK;\n");s.finish()
  note("J79:201:handoff:sealed");ck(pos==len(tags79))
  return out,seal
 except Exception:raise old.HOLD("J78 not verified; dispose without retry") from None

def handoff_labels():
 return ("J79:201:handoff:package",)+tuple("J79:201:handoff:"+v for v in c.label_trace())+("J79:201:handoff:sealed",)
