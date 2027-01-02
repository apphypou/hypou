"""J81 held predecessor replay of exact J80 #206–209 metadata-only controller; exact actual205 archival binding
and same-run fresh205 seal are prerequisites. No clients, providers, or DML.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j80_handoff205_held as handoff
import j81_handoff209_held as nextseal
import j80_source_held as p
import j80_capture_held as c
import j79_capture_held as oldcap
ck=hd.ck
ACTUAL205=("b5e9c66c24ba13de5cb8085589d60fd03d614759",53217438050,164799995528,18433751799,68325,"583a2db79771cfbec2cc260b319abc979af8af62aa48600217067cf72be8d5de",23628,"c64c2a66809e54e6507ee4f6f196ac27d02f5f7dd723a6c198e8ad2effbf2a85")
ORDINALS=(206,207,208,209)
def read_source(root,i):
 pin=p.pin(i);size=pin[2][0];base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/pin[1];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==size)
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,size));raw=stream.read(size+1)
 ck(len(raw)==size);p.admit(i,raw);return raw
def local_mark(s,i,k):
 ck(type(i)is int and i in ORDINALS and k in ("source","commit"))
 v=("J80:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J80:205:package"]+["J80:205:unprojected:"+v for v in oldcap.labels(205)]+["J80:205:digest_verified"]+["J80:205:base:"+v for v in c.labels(205)]+["J80:205:projection_verified"]
 for i in ORDINALS:
  p="J80:"+str(i)+":"
  out.extend([p+"package_pre",p+"source_admission"]+[p+"pre:"+v for v in c.labels(i-1)]+[p+"pre_equal",p+"source_possible",p+"source_ack"]+[p+"post:"+v for v in c.labels(i)]+[p+"typed_and_full_delta",p+"retirement_verified",p+"post_verified",p+"commit_possible",p+"commit_ack",p+"package_post"]+[p+"fresh:"+v for v in c.labels(i)]+[p+"fresh_retirement_verified",p+"fresh_verified",p+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J80:205:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  prior=oldcap.capture(s,205,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J80:205:unprojected:"+v));handoff.verify(prior,seal);say("J80:205:digest_verified")
  base=read_fr(s,205,True,"J80:205:base:");ck(c.predecessor(base,prior));say("J80:205:projection_verified");s.write(b"ROLLBACK;\n");s.finish()
 last=205
 for i in ORDINALS:
  ck(last+1==i);pr="J80:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_admission");raw=read(root,i);payload=p.admit(i,raw);ck(payload!=raw and payload.endswith(b"\n"))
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
 ck(pos==len(plan)and last==209 and base[10].policy is not None and c.m.oid(base[10].policy[0]) and c.m.oid(base[4].policy[0]));return (ORDINALS,pair,media,cleanup,avatar,bucket,base[4].policy[0],base[10].policy[0]),base
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(predecessor)is tuple and len(predecessor)==len(ACTUAL205) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL205)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(8,raw)==len(raw))
  result,base=sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
  return result,bridge(base,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),md5,pair,media,cleanup,avatar,bucket,emit9)
 except Exception:raise old.HOLD("J81 predecessor not verified; dispose without retry") from None
def bridge_labels():
 return ("J81:209:bridge:package",)+tuple("J81:209:bridge:"+v for v in c.labels(209))+("J81:209:bridge:fresh_verified",)
def emit9(v):
 ck(type(v)is str and v in frozenset(bridge_labels()));raw=v.encode("ascii")+b"\n";ck(os.write(9,raw)==len(raw))
def bridge(base,connect,probe,md5,pair,media,cleanup,avatar,bucket,emit):
 plan=bridge_labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 say("J81:209:bridge:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  fresh=c.capture(s,209,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J81:209:bridge:"+v))
  ck(fresh==base);s.write(b"ROLLBACK;\n");s.finish()
 ck(probe()==pkg);say("J81:209:bridge:fresh_verified");ck(pos==len(plan))
 return nextseal.fingerprint(fresh)

