"""J84 predecessor exact J83 #217–220 metadata-only replay; exact actual216 archival binding
and same-run fresh216 seal are prerequisites. No clients, providers, or DML.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j83_handoff216_held as handoff
import j84_handoff220_held as nextseal
import j83_worker_held as worker
import j83_item_staged_held as staged
import j83_capture_held as c
import j82_capture_held as oldcap
ck=hd.ck
ACTUAL216=("6a48dd5d362aac379f6e9f55fb78ae47d456800a",53227118376,164831252046,18435684658,97688,"7bdf74418f7765e9129b7960ffaa5e067f7a411c0379008ba705275a6c481a50",32677,"f383213b0ade8be9a75f0c2daa11c643c0b415620597bb286aeda49175a0c51b")
ORDINALS=(217,218,219,220)
def read_source(root,i):
 ck(type(i)is int and i in ORDINALS)
 return staged.read_source(root,i)if i==217 else worker.read_source(root,i)
def admit(i,raw):
 ck(type(i)is int and i in ORDINALS)
 v=staged.admit(i,raw)if i==217 else worker.admit(i,raw)
 if i==220:ck(v is None)
 else:ck(type(v)is bytes and v!=raw and v.endswith(b"\n"))
 return v
def local_mark(s,i,k):
 ck(type(i)is int and i in (217,218,219)and k in ("source","commit"))
 v=("J83:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J83:216:package"]+["J83:216:unprojected:"+v for v in oldcap.labels(216)]+["J83:216:digest_verified"]+["J83:216:base:"+v for v in c.labels(216)]+["J83:216:projection_verified"]
 for i in ORDINALS:
  p="J83:"+str(i)+":"
  out.extend([p+"package_pre",p+"source_bytes"]+[p+"pre:"+v for v in c.labels(i-1)]+[p+"pre_equal",p+"source_admission"])
  if i==217:out.append(p+"historical_backfill_omitted")
  out.extend([p+"source_possible",p+"source_ack"]if i!=220 else[p+"digest_only_no_source_sql"])
  out.extend([p+"post:"+v for v in c.labels(i)]+[p+"typed_and_full_delta",p+"post_verified"])
  out.extend([p+"commit_possible",p+"commit_ack"]if i!=220 else[p+"readonly_rollback_verified"])
  out.extend([p+"package_post"]+[p+"fresh:"+v for v in c.labels(i)]+[p+"fresh_verified",p+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J83:216:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  prior=oldcap.capture(s,216,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J83:216:unprojected:"+v));handoff.verify(prior,seal);say("J83:216:digest_verified")
  base=read_fr(s,216,True,"J83:216:base:");ck(c.predecessor(base,prior));say("J83:216:projection_verified");s.write(b"ROLLBACK;\n");s.finish()
 last=216
 for i in ORDINALS:
  ck(last+1==i);pr="J83:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_bytes");raw=read(root,i)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY if i==220 else old.BEGIN)
   before=read_fr(s,last,i==220,pr+"pre:");say(pr+"pre_equal");ck(before==base)
   say(pr+"source_admission");payload=admit(i,raw)
   if i==217:say(pr+"historical_backfill_omitted")
   if i!=220:
    say(pr+"source_possible");s.write(payload);local_mark(s,i,"source");say(pr+"source_ack")
   else:say(pr+"digest_only_no_source_sql")
   after=read_fr(s,i,i==220,pr+"post:");say(pr+"typed_and_full_delta");ck(c.delta(i,before,after));say(pr+"post_verified");ck(probe()==pkg)
   if i!=220:
    say(pr+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(pr+"commit_ack");s.finish()
   else:s.write(b"ROLLBACK;\n");s.finish();say(pr+"readonly_rollback_verified")
  say(pr+"package_post");ck(probe()==pkg)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=read_fr(s,i,True,pr+"fresh:");ck(fresh==after);s.write(b"ROLLBACK;\n");s.finish()
  say(pr+"fresh_verified");say(pr+"done");last=i;base=fresh
 frame=base[1];ck(pos==len(plan)and last==220 and frame[2].policies[0].oid!=cleanup[0]and frame[2].policies[1].oid==cleanup[1]and c.m.oid(frame[1][1][4].policy[0])and c.m.oid(frame[1][1][10].policy[0]))
 return (ORDINALS,pair,media,cleanup,avatar,bucket,frame[1][1][4].policy[0],frame[1][1][10].policy[0],frame[2].policies[0].oid,frame[2].policies[1].oid),base,pkg
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(ACTUAL216)is tuple and type(predecessor)is tuple and len(predecessor)==len(ACTUAL216) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL216)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(12,raw)==len(raw))
  packet,frame,pkg=sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
  digest=nextseal.fingerprint(frame);ck(ext.package(cid,work)==pkg)
  with j59.Session(cid,work)as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
   exact=c.capture(s,220,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:None)
   ck(exact==frame and nextseal.verify(exact,digest));s.write(b"ROLLBACK;\n");s.finish()
  raw=b"J84:220:predecessor_sealed\n";ck(os.write(13,raw)==len(raw))
  return packet+(digest,)
 except Exception:raise old.HOLD("J83 predecessor not verified; dispose without retry") from None
