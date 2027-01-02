"""J85 predecessor exact J84 #221–223 metadata-only replay; exact actual220 archival binding
and same-run fresh220 seal are prerequisites. No clients, providers, or DML.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j84_handoff220_held as handoff
import j85_handoff223_held as nextseal
import j84_auth_item_held as authitem
import j84_trade_event_held as trade
import j84_capture_held as c
import j83_capture_held as oldcap
ck=hd.ck
ACTUAL220=("dc756f228d8377add64c670650189b71326f12fb",53229630840,164839410420,18438237295,109066,"2c3e5e3869adb27fe5fd00989d38e5555dec3a0ae5c8a6f47c4f8f7292b39dbb",36004,"767afdcb2f0b2705974e5fdef45ecc57e3e9e31da5f3f7099e3f760625bdd6a0")
ORDINALS=(221,222,223)
def read_source(root,i):
 ck(type(i)is int and i in ORDINALS)
 return trade.read_source(root,i)if i==222 else authitem.read_source(root,i)
def admit(i,raw):
 ck(type(i)is int and i in ORDINALS)
 v=trade.admit(i,raw)if i==222 else authitem.admit(i,raw)
 ck(type(v)is bytes and v.endswith(b"\n")and (v==raw)is(i!=222))
 return v
def local_mark(s,i,k):
 ck(type(i)is int and i in ORDINALS and k in ("source","commit"))
 v=("J84:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J84:220:package"]+["J84:220:unprojected:"+v for v in oldcap.labels(220)]+["J84:220:digest_verified"]+["J84:220:base:"+v for v in c.labels(220)]+["J84:220:projection_verified"]
 for i in ORDINALS:
  p="J84:"+str(i)+":"
  out.extend([p+"package_pre",p+"source_bytes"]+[p+"pre:"+v for v in c.labels(i-1)]+[p+"pre_equal",p+"source_admission"])
  out.append(p+("original_source_only"if i!=222 else"wrapper_only_derivative"))
  out.extend([p+"source_possible",p+"source_ack"])
  out.extend([p+"post:"+v for v in c.labels(i)]+[p+"typed_and_full_delta",p+"post_verified",p+"commit_possible",p+"commit_ack"])
  out.extend([p+"package_post"]+[p+"fresh:"+v for v in c.labels(i)]+[p+"fresh_verified",p+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J84:220:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  prior=oldcap.capture(s,220,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J84:220:unprojected:"+v));handoff.verify(prior,seal);say("J84:220:digest_verified")
  base=read_fr(s,220,True,"J84:220:base:");ck(c.predecessor(base,prior));say("J84:220:projection_verified");s.write(b"ROLLBACK;\n");s.finish()
 last=220
 for i in ORDINALS:
  ck(last+1==i);pr="J84:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_bytes");raw=read(root,i)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
   before=read_fr(s,last,False,pr+"pre:");say(pr+"pre_equal");ck(before==base)
   say(pr+"source_admission");payload=admit(i,raw);say(pr+("original_source_only"if i!=222 else"wrapper_only_derivative"))
   say(pr+"source_possible");s.write(payload);local_mark(s,i,"source");say(pr+"source_ack")
   after=read_fr(s,i,False,pr+"post:");say(pr+"typed_and_full_delta");ck(c.delta(i,before,after));say(pr+"post_verified");ck(probe()==pkg)
   say(pr+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(pr+"commit_ack");s.finish()
  say(pr+"package_post");ck(probe()==pkg)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=read_fr(s,i,True,pr+"fresh:");ck(fresh==after);s.write(b"ROLLBACK;\n");s.finish()
  say(pr+"fresh_verified");say(pr+"done");last=i;base=fresh
 frame=base[1][1];ck(pos==len(plan)and last==223 and frame[2].policies[0].oid!=cleanup[0]and frame[2].policies[1].oid==cleanup[1]and c.m.oid(frame[1][1][4].policy[0])and c.m.oid(frame[1][1][10].policy[0]))
 return (ORDINALS,pair,media,cleanup,avatar,bucket,frame[1][1][4].policy[0],frame[1][1][10].policy[0],frame[2].policies[0].oid,frame[2].policies[1].oid),base,pkg
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(ACTUAL220)is tuple and type(predecessor)is tuple and len(predecessor)==len(ACTUAL220) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL220)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(14,raw)==len(raw))
  packet,frame,pkg=sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
  digest=nextseal.fingerprint(frame);ck(ext.package(cid,work)==pkg)
  with j59.Session(cid,work)as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
   exact=c.capture(s,223,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:None)
   ck(exact==frame and nextseal.verify(exact,digest));s.write(b"ROLLBACK;\n");s.finish()
  raw=b"J85:223:predecessor_sealed\n";ck(os.write(15,raw)==len(raw))
  return packet+(digest,)
 except Exception:raise old.HOLD("J84 predecessor not verified; dispose without retry") from None
