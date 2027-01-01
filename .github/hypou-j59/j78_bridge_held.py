"""Held in-process bridge. The shell may receive only this single trace-free digest
for a freshly checked, complete #199 receipt. Never emit raw data/identifiers.
No general callbacks are exposed by the actual controller.
"""
import re
import j61_control as old
import j77_assembly_held as a77
import j77_dependencies_adapter_held as deps
import j77_typed_held as tm
import j78_capture_held as c
import j78_handoff_digest_held as hd
ck=hd.ck
def validate(obs,edges,anchor,fr):
 ck(type(obs)is a77.Observation and type(edges)is deps.Bound and type(anchor)is a77.Anchor and edges.stage==obs.typed.stage==obs.new.stage==obs.legacy.stage==199)
 ck(tm.verify(obs.typed,a77.physical.PRIVATE_DEFAULTS,a77.physical.PRIVATE_PIN))
 ck(type(fr)is tuple and len(fr)==8 and fr[0]==199 and fr[4]==obs.legacy.catalog and fr[7]==anchor.package)
 p,d=fr[1],fr[2];ck(type(p)is c.p.Receipt and p.stage==199 and p.index is None)
 i=obs.new.identities;msg_oid,msg_type=i[8][3],i[4]
 ck(fr[6]==(obs.legacy.stock,obs.legacy.extensions,(msg_oid,msg_type)) and p.table.header[:3]==(msg_oid,msg_type,i[0]) and (1259,msg_oid)in d)
 bind,md,bu=c.seal_args(anchor.md5,anchor.pair,anchor.media,anchor.cleanup,anchor.avatar,anchor.bucket)
 ck(fr[5]==(bind,md,(b"BUCKET:"+bu.encode()+b"\n",b"BUCKET:"+anchor.prior166.encode()+b"\n",anchor.inv[0][1]))and fr[5][2][0]==obs.legacy.bucket and fr[6][0]==anchor.inv[0][0])
 rr=dict(obs.new.routines)["public.send_message"];q=p.functions[0][0];ck(rr.oid==q[1]and (1255,rr.oid)in d and rr.signature=="uuid,text,text,text"and (rr.body_bytes,rr.body_sha)==tuple(q[28:30])and rr.acl==q[33]==c.p.SEND_ACL)
 ck(obs.legacy.directory.funcs[rr.oid][:3]==("public","send_message",rr.signature)and p.stock.owner==i[0]and p.stock.namespace==i[1] and p.stock.plpgsql==dict(edges.ids.languages)["plpgsql"])
 return hd.fingerprint(fr)
def labels():return ("begin",)+a77.labels(199)+deps.labels(199)+("prior_equal",)+c.label_trace()+("digest","done")
def prove(connect,anchor,accepted,accepted_deps,emit):
 ck(type(anchor)is a77.Anchor and type(accepted)is a77.Observation and type(accepted_deps)is deps.Bound)
 # Previous run already emitted its exact 1129 fixed labels. This quiet verifier
 # admits only the hardcoded ordered in-memory corroboration trace below.
 plan=labels();k=0
 def step(label):
  nonlocal k
  ck(k<len(plan)and label==plan[k]);emit("J78:199:handoff:"+label);k+=1
 step("begin")
 with connect()as s:
  old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
  obs=a77.capture(s,199,True,anchor,step);edges=deps.capture(s,199,obs,anchor,step);step("prior_equal");ck(obs==accepted and edges==accepted_deps)
  new=c.capture(s,199,True,anchor.md5,anchor.pair,anchor.media,anchor.cleanup,anchor.avatar,anchor.bucket,anchor.package,step)
  step("digest");stamp=validate(obs,edges,anchor,new)
  s.write(b"ROLLBACK;\n");s.finish()
 step("done");ck(k==len(plan));return hd.validate_hex(stamp)
def run(*args,**kwargs):raise old.HOLD("Held: verify actual 199 and review sealed bridge before use")
