"""J83 predecessor exact J82 #213–216 metadata-only replay; exact actual212 archival binding
and same-run fresh212 seal are prerequisites. No clients, providers, or DML.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j82_handoff212_held as handoff
import j83_handoff216_held as nextseal
import j82_item_media_held as p
import j82_capture_held as c
import j81_capture_held as oldcap
ck=hd.ck
ACTUAL212=("79219e155fbd664657bf501ff12edf8f6cdec96d",53224732436,164823514935,18435698146,87133,"aad19e0e70f93c520174aeb1219c4e831cadfad454b5b4331936e600e14fa33e",29276,"12a73f0e87adb797ffd3dfe354199dbbd3f72eb32946316429ed4a72dacc6fdf")
ORDINALS=(213,214,215,216)
def read_source(root,i):
 pin=p.pin(i);size=pin[2][0];base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/pin[1];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==size)
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,size));raw=stream.read(size+1)
 ck(len(raw)==size);p.admit(i,raw);return raw
def local_mark(s,i,k):
 ck(type(i)is int and i in ORDINALS and k in ("source","commit"))
 v=("J82:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J82:212:package"]+["J82:212:unprojected:"+v for v in oldcap.labels(212)]+["J82:212:digest_verified"]+["J82:212:base:"+v for v in c.labels(212)]+["J82:212:projection_verified"]
 for i in ORDINALS:
  p="J82:"+str(i)+":"
  out.extend([p+"package_pre",p+"source_admission"]+[p+"pre:"+v for v in c.labels(i-1)]+[p+"pre_equal",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in c.labels(i)]+[p+"typed_and_full_delta",p+"retirement_verified",p+"post_verified",p+"commit_possible",p+"commit_ack",p+"package_post"]+[p+"fresh:"+v for v in c.labels(i)]+[p+"fresh_retirement_verified",p+"fresh_verified",p+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J82:212:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  prior=oldcap.capture(s,212,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J82:212:unprojected:"+v));handoff.verify(prior,seal);say("J82:212:digest_verified")
  base=read_fr(s,212,True,"J82:212:base:");ck(c.predecessor(base,prior));say("J82:212:projection_verified");s.write(b"ROLLBACK;\n");s.finish()
 last=212
 for i in ORDINALS:
  ck(last+1==i);pr="J82:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_admission");raw=read(root,i);payload=p.admit(i,raw);ck(payload!=raw and payload.endswith(b"\n"))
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
 ck(pos==len(plan)and last==216 and base[2].policies[0].oid!=cleanup[0] and base[2].policies[1].oid==cleanup[1] and c.m.oid(base[1][1][4].policy[0])and c.m.oid(base[1][1][10].policy[0])and c.m.oid(base[2].policies[0].oid));return (ORDINALS,pair,media,cleanup,avatar,bucket,base[1][1][4].policy[0],base[1][1][10].policy[0],base[2].policies[0].oid,base[2].policies[1].oid),base,pkg
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(predecessor)is tuple and len(predecessor)==len(ACTUAL212) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL212)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(10,raw)==len(raw))
  packet,frame,pkg=sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
  digest=nextseal.fingerprint(frame)
  ck(ext.package(cid,work)==pkg)
  with j59.Session(cid,work)as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
   exact=c.capture(s,216,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:None)
   ck(exact==frame and nextseal.verify(exact,digest));s.write(b"ROLLBACK;\n");s.finish()
  # Seal is generated only after exact J82 final fresh readback and separately
  # reattested full unprojected #216 metadata in a new read-only session.
  raw=("J83:216:predecessor_sealed\n").encode();ck(os.write(11,raw)==len(raw))
  return packet+(digest,)
 except Exception:raise old.HOLD("J82 predecessor not verified; dispose without retry") from None
