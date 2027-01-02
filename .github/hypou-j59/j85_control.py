"""J85 #224–226 metadata-only controller; exact actual223 archival binding
and same-run fresh223 seal are prerequisites. No clients, providers, or DML.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j85_handoff223_held as handoff
import j85_source_held as source
import j85_capture_held as c
import j84_capture_held as oldcap
ck=hd.ck
ACTUAL223=("a72d0adeb2597302e705318c9ac69c333ab74613",53231814542,164846425128,18439406771,121027,"f0d80ec82e179798e9dfdc7c5b23467b07ba8dc502a6d94d3856e4b46801d18a",38093,"40c38f83f61dd5564d4c294b70dcdd8abfb9a079639711a4507122e47c77a968")
ORDINALS=(224,225,226)
def read_source(root,i):ck(type(i)is int and i in ORDINALS);return source.read_source(root,i)
def admit(i,raw):
 ck(type(i)is int and i in ORDINALS);v=source.admit(i,raw);ck(type(v)is bytes and v.endswith(b"\n")and v!=raw);return v
def local_mark(s,i,k):
 ck(type(i)is int and i in ORDINALS and k in ("source","commit"))
 v=("J85:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J85:223:package"]+["J85:223:unprojected:"+v for v in oldcap.labels(223)]+["J85:223:digest_verified"]+["J85:223:base:"+v for v in c.labels(223)]+["J85:223:projection_verified"]
 for i in ORDINALS:
  p="J85:"+str(i)+":"
  out.extend([p+"package_pre",p+"source_bytes"]+[p+"pre:"+v for v in c.labels(i-1)]+[p+"pre_equal",p+"source_admission"])
  out.append(p+("historical_backfill_omitted"if i==224 else"wrapper_only_derivative"))
  out.extend([p+"source_possible",p+"source_ack"])
  out.extend([p+"post:"+v for v in c.labels(i)]+[p+"typed_and_full_delta",p+"old_queue_retired",p+"post_verified",p+"commit_possible",p+"commit_ack"])
  out.extend([p+"package_post"]+[p+"fresh:"+v for v in c.labels(i)]+[p+"fresh_old_queue_retired",p+"fresh_verified",p+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,anchor,lambda v:say(prefix+v))
 say("J85:223:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  prior=oldcap.capture(s,223,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J85:223:unprojected:"+v));handoff.verify(prior,seal);say("J85:223:digest_verified");anchor=c.prior_anchor(prior)
  base=read_fr(s,223,True,"J85:223:base:");ck(c.predecessor(base,prior));say("J85:223:projection_verified");s.write(b"ROLLBACK;\n");s.finish()
 last=223
 for i in ORDINALS:
  ck(last+1==i);pr="J85:"+str(i)+":";say(pr+"package_pre");ck(probe()==pkg);say(pr+"source_bytes");raw=read(root,i)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.BEGIN)
   before=read_fr(s,last,False,pr+"pre:");say(pr+"pre_equal");ck(before==base)
   say(pr+"source_admission");payload=admit(i,raw);say(pr+("historical_backfill_omitted"if i==224 else"wrapper_only_derivative"))
   say(pr+"source_possible");s.write(payload);local_mark(s,i,"source");say(pr+"source_ack")
   after=read_fr(s,i,False,pr+"post:");say(pr+"typed_and_full_delta");ck(c.delta(i,before,after));c.gone(s,i,after);say(pr+"old_queue_retired");say(pr+"post_verified");ck(probe()==pkg)
   say(pr+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(pr+"commit_ack");s.finish()
  say(pr+"package_post");ck(probe()==pkg)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=read_fr(s,i,True,pr+"fresh:");ck(fresh==after);c.gone(s,i,fresh);say(pr+"fresh_old_queue_retired");s.write(b"ROLLBACK;\n");s.finish()
  say(pr+"fresh_verified");say(pr+"done");last=i;base=fresh
 frame=base[1][1][1];ck(pos==len(plan)and last==226 and frame[2].policies[0].oid!=cleanup[0]and frame[2].policies[1].oid==cleanup[1]and c.m.oid(frame[1][1][4].policy[0])and c.m.oid(frame[1][1][10].policy[0]))
 return ORDINALS,pair,media,cleanup,avatar,bucket,frame[1][1][4].policy[0],frame[1][1][10].policy[0],frame[2].policies[0].oid,frame[2].policies[1].oid
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(ACTUAL223)is tuple and type(predecessor)is tuple and len(predecessor)==len(ACTUAL223) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL223)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(16,raw)==len(raw))
  return sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
 except Exception:raise old.HOLD("J85 not verified; dispose without retry") from None
