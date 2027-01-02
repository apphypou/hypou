"""Held J82 predecessor replay of exact J81 #210–212; actual209 archival binding mandatory.
210 exact guarded publication no-op, 211 dormant DDL, 212 digest-only omission.
No app routine invocation, provider, clients, data mutation or external action.
"""
import os,stat
from pathlib import Path
import j61_control as old
import j78_handoff_digest_held as hd
import j81_handoff209_held as handoff
import j82_handoff212_held as nextseal
import j81_source_held as p
import j81_capture_held as c
import j80_capture_held as oldcap
ck=hd.ck
ACTUAL209=("d17702400c23015cfc109473c5f2cb5629d95518",53221907840,164814318096,18434602703,77438,"6a0b9487bc4500cc6ee3bda1a44a9ef7502be4021cac8969996b5575792bb681",27112,"39eddeb3a290a92a2fe8ff90d650afab4fa8199b6245b4d6df75c64e837ea095")
ORDINALS=(210,211,212)
def read_source(root,i):
 pin=p.pin(i);size=pin["full"][0];base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/pin["path"];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==size)
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,size));raw=stream.read(size+1)
 ck(len(raw)==size and p.digest(raw)==pin["full"]);return raw
def local_mark(s,i,k):
 ck(type(i)is int and i in(210,211)and k in("source","commit"))
 v=("J81:"+str(i)+":"+k).encode();s.write(b"SELECT '"+v+b"';\n");ck(s.line(len(v)+1)==v+b"\n")
def labels():
 out=["J81:209:package"]+["J81:209:unprojected:"+v for v in oldcap.labels(209)]+["J81:209:digest_verified"]+["J81:209:base:"+v for v in c.labels(209)]+["J81:209:projection_verified"]
 for i in ORDINALS:
  pre="J81:"+str(i)+":"
  out.extend([pre+"package_pre",pre+"source_bytes"]+[pre+"pre:"+v for v in c.labels(i-1)]+[pre+"pre_equal"])
  if i==210:out.append(pre+"existing_ratings_membership_verified")
  out.append(pre+"source_admission")
  out.extend([pre+"source_possible",pre+"source_ack"]if i!=212 else[pre+"digest_only_no_source_sql"])
  out.extend([pre+"post:"+v for v in c.labels(i)]+[pre+"typed_and_full_delta",pre+"post_verified"])
  out.extend([pre+"commit_possible",pre+"commit_ack"]if i!=212 else[pre+"readonly_rollback_verified"])
  out.extend([pre+"package_post"]+[pre+"fresh:"+v for v in c.labels(i)]+[pre+"fresh_verified",pre+"done"])
 ck(len(set(out))==len(out));return tuple(out)
def sequence(root,read,connect,probe,seal,md5,pair,media,cleanup,avatar,bucket,emit):
 seal=hd.validate_hex(seal);c.cap78.seal_args(md5,pair,media,cleanup,avatar,bucket);plan=labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 def read_fr(s,i,ro,prefix):
  return c.capture(s,i,ro,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say(prefix+v))
 say("J81:209:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  prior=oldcap.capture(s,209,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J81:209:unprojected:"+v));handoff.verify(prior,seal);say("J81:209:digest_verified")
  base=read_fr(s,209,True,"J81:209:base:");ck(c.predecessor(base,prior));say("J81:209:projection_verified");s.write(b"ROLLBACK;\n");s.finish()
 last=209
 for i in ORDINALS:
  ck(last+1==i);pre="J81:"+str(i)+":";say(pre+"package_pre");ck(probe()==pkg);say(pre+"source_bytes");raw=read(root,i)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY if i==212 else old.BEGIN)
   before=read_fr(s,last,i==212,pre+"pre:");say(pre+"pre_equal");ck(before==base)
   if i==210:
    ratings=tuple(v for v in before[2].publication.members if v[4]=="ratings");ck(len(ratings)==1 and ratings[0][2]==before[4][0]);say(pre+"existing_ratings_membership_verified")
   say(pre+"source_admission");kind,payload=p.admit(i,raw)
   if i==210:ck(kind=="guarded_existing_membership_noop"and type(payload)is bytes and payload==raw)
   elif i==211:ck(kind=="dormant_trigger_ddl"and type(payload)is bytes and payload!=raw)
   else:ck(kind=="digest_only_no_source_sql"and payload is None)
   if i!=212:
    ck(payload.endswith(b"\n"));say(pre+"source_possible");s.write(payload);local_mark(s,i,"source");say(pre+"source_ack")
   else:say(pre+"digest_only_no_source_sql")
   after=read_fr(s,i,i==212,pre+"post:");say(pre+"typed_and_full_delta");ck(c.delta(i,before,after));say(pre+"post_verified");ck(probe()==pkg)
   if i!=212:
    say(pre+"commit_possible");s.write(b"COMMIT;\n");local_mark(s,i,"commit");say(pre+"commit_ack");s.finish()
   else:s.write(b"ROLLBACK;\n");s.finish();say(pre+"readonly_rollback_verified")
  say(pre+"package_post");ck(probe()==pkg)
  with connect()as s:
   old.scalar(s,b"SELECT true;\n");s.write(old.READONLY);fresh=read_fr(s,i,True,pre+"fresh:");ck(fresh==after);s.write(b"ROLLBACK;\n");s.finish()
  say(pre+"fresh_verified");say(pre+"done");last=i;base=fresh
 ck(pos==len(plan)and last==212 and base[2].function is not None and base[2].trigger is not None and c.m.oid(base[1][4].policy[0])and c.m.oid(base[1][10].policy[0]))
 return (ORDINALS,pair,media,cleanup,avatar,bucket,base[1][4].policy[0],base[1][10].policy[0],True),base
def run(root,cid,work,seal,predecessor,md5,pair,media,cleanup,avatar,bucket):
 import control as j59
 import j64_ext as ext
 try:
  ck(type(predecessor)is tuple and len(predecessor)==len(ACTUAL209) and all(type(x)is type(y)and x==y for x,y in zip(predecessor,ACTUAL209)))
  root=Path(root).resolve(strict=True);hd.validate_hex(seal);tags=frozenset(labels())
  def emit(v):
   ck(type(v)is str and v in tags);raw=v.encode("ascii")+b"\n";ck(os.write(9,raw)==len(raw))
  result,base=sequence(root,read_source,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),seal,md5,pair,media,cleanup,avatar,bucket,emit)
  return result,bridge(base,lambda:j59.Session(cid,work),lambda:ext.package(cid,work),md5,pair,media,cleanup,avatar,bucket,emit10)
 except Exception:raise old.HOLD("J82 predecessor not verified; dispose without retry") from None
def bridge_labels():
 return ("J82:212:bridge:package",)+tuple("J82:212:bridge:"+v for v in c.labels(212))+("J82:212:bridge:fresh_verified",)
def emit10(v):
 ck(type(v)is str and v in frozenset(bridge_labels()));raw=v.encode("ascii")+b"\n";ck(os.write(10,raw)==len(raw))
def bridge(base,connect,probe,md5,pair,media,cleanup,avatar,bucket,emit):
 plan=bridge_labels();pos=0
 def say(v):
  nonlocal pos
  ck(pos<len(plan)and plan[pos]==v);emit(v);pos+=1
 say("J82:212:bridge:package");pkg=probe()
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  fresh=c.capture(s,212,True,md5,pair,media,cleanup,avatar,bucket,pkg,lambda v:say("J82:212:bridge:"+v))
  ck(fresh==base);s.write(b"ROLLBACK;\n");s.finish()
 ck(probe()==pkg);say("J82:212:bridge:fresh_verified");ck(pos==len(plan))
 return nextseal.fingerprint(fresh)

