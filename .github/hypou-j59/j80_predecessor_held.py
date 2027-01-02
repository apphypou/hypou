"""J80 exact J79 predecessor #202–205 metadata-only replay; exact actual201 archival binding
and same-run fresh201 seal are prerequisites. No clients, providers, or DML.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j79_handoff201_held as handoff
import j80_handoff205_held as nextseal
import j79_source_held as p
import j79_capture_held as c
ck=hd.ck
ACTUAL201=("732d0836597bcfa3af4ec77766a1220124b46162",53211100495,164779903156,18430926534,60091,"d4fc33333880de538a45c3746c2410db2b8f6728a34a529500af336e5e4e5bda",20050,"838766d0712bba28e552a8d4cdff43df6a55edb386ed196a5e17eb72064b0eee")
ORDINALS=(202,203,204,205)
def read_source(root,i):
 pin=p.pin(i);size=pin[2][0];base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/pin[1];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==size)
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,size));raw=stream.read(size+1)
 ck(len(raw)==size);p.admit(i,raw);return raw
def local_mark(s,i,k):
 ck(type(i)is int and i in ORDINALS and k in ("source","commit"))
 v=("J79:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J79:201:package"]+["J79:201:base:"+v for v in c.labels(201)]+["J79:201:digest_verified"]
 for i in ORDINALS:
  p="J79:"+str(i)+":"
  out.extend([p+"package_pre",p+"source_admission"]+[p+"pre:"+v for v in c.labels(i-1)]+[p+"pre_equal",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in c.labels(i)]+[p+"typed_and_full_delta",p+"retirement_verified",p+"post_verified",p+"commit_possible",p+"commit_ack",p+"package_post"]+[p+"fresh:"+v for v in c.labels(i)]+[p+"fresh_retirement_verified",p+"fresh_verified",p+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J79:201:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  base=read_fr(s,201,True,"J79:201:base:");handoff.verify(base[1],seal);s.write(b"ROLLBACK;\n");s.finish()
 say("J79:201:digest_verified");last=201
 for i in ORDINALS:
  ck(last+1==i);pr="J79:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_admission");raw=read(root,i);payload=p.admit(i,raw);ck(payload!=raw and payload.endswith(b"\n"))
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
   before=read_fr(s,last,False,pr+"pre:");say(pr+"pre_equal");ck(before==base)
   say(pr+"source_possible");s.write(payload);local_mark(s,i,"source");say(pr+"source_ack")
   after=read_fr(s,i,False,pr+"post:");say(pr+"typed_and_full_delta");ck(c.delta(i,before,after));c.gone(s,i,before);say(pr+"retirement_verified");say(pr+"post_verified");ck(probe()==pkg)
   say(pr+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(pr+"commit_ack");s.finish()
  say(pr+"package_post");ck(probe()==pkg)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=read_fr(s,i,True,pr+"fresh:");ck(fresh==after);c.gone(s,i,before);say(pr+"fresh_retirement_verified");s.write(b"ROLLBACK;\n");s.finish()
  say(pr+"fresh_verified");say(pr+"done");last=i;base=fresh
 ck(pos==len(plan)and last==205 and base[4].policy is not None and c.m.oid(base[4].policy[0]));return (ORDINALS,pair,media,cleanup,avatar,bucket,base[4].policy[0]),base
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(predecessor)is tuple and len(predecessor)==len(ACTUAL201) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL201)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(7,raw)==len(raw))
  result,base=sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
  return result,bridge(base,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),md5,pair,media,cleanup,avatar,bucket,emit8)
 except Exception:raise old.HOLD("J80 predecessor not verified; dispose without retry") from None
def bridge_labels():
 return ("J80:205:bridge:package",)+tuple("J80:205:bridge:"+v for v in c.labels(205))+("J80:205:bridge:fresh_verified",)
def emit8(v):
 ck(type(v)is str and v in frozenset(bridge_labels()));raw=v.encode("ascii")+b"\n";ck(os.write(8,raw)==len(raw))
def bridge(base,connect,probe,md5,pair,media,cleanup,avatar,bucket,emit):
 plan=bridge_labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 say("J80:205:bridge:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  fresh=c.capture(s,205,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J80:205:bridge:"+v))
  ck(fresh==base);s.write(b"ROLLBACK;\n");s.finish()
 ck(probe()==pkg);say("J80:205:bridge:fresh_verified");ck(pos==len(plan))
 return nextseal.fingerprint(fresh)

