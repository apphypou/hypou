"""Held #225 exact same-OID send_message audio idempotency body-only readback.
All existing receipt stock/table/request index/ACL/defaults/dependencies remain
checked by exact J78 source. Only separately pinned new body is projected
for prior equality; current actual typed receipt is separately retained.
No routine invocation, provider or clients; wait actual223 plus #224 closure.
"""
import json
from dataclasses import replace
import j78_200_201_held as oldsend
import j77_pg_metadata_held as ph
import j77_typed_held as m
ck=m.ck
STAGES=(223,224,225,226)
OLD=(2854,"61c6e65fa7525128edfdb74ff780dc6e810f6cbc379e3e051a63d2f5ffd5b063")
NEW=(3012,"03d9347375f181c7d07c3133b9fa24242db908a0a47fef19eb4b77cc0894b726")
def stage_ok(i):ck(type(i)is int and i in STAGES)
def parse(b,i,st,t):
 stage_ok(i)
 if i<=224:return oldsend.parse_fns(b,201,st,t)
 x=ph.frame(b,65536);ck(type(x)is list and len(x)==8 and type(x[0])is list and len(x[0])==2 and type(x[0][0])is list and len(x[0][0])==35 and ph.equal(x[0][0][28:30],list(NEW)))
 x[0][0][28:30]=list(OLD)
 norm=oldsend.parse_fns((json.dumps(x,separators=(",",":"))+"\n").encode(),201,st,t)
 f=norm[0][0];return ((f[:28]+NEW+f[30:],norm[0][1]),)+norm[1:]
def normalized(r,i):
 stage_ok(i);ck(type(r)is oldsend.Receipt and r.stage==201 and type(r.functions)is tuple and len(r.functions)==8 and len(r.functions[0])==2)
 if i<=224:return r
 f=r.functions[0][0];ck(type(f)is tuple and f[28:30]==NEW)
 z=((f[:28]+OLD+f[30:],r.functions[0][1]),)+r.functions[1:]
 return replace(r,functions=z)
def capture(s,i,table_oid,type_oid,emit):
 import j61_control as old
 import j63_meta as prior
 stage_ok(i);s.write(old.SCOPE)
 emit("stock");s.write(oldsend.stock_sql());st=oldsend.parse_stock(s.line(16384))
 emit("messages");s.write(oldsend.table_sql());t=oldsend.parse_table(s.line(131072),201,st,table_oid,type_oid)
 emit("request_index");s.write(oldsend.index_sql(201));ix=oldsend.parse_index(s.line(65536),201,st,t)
 emit("routines");s.write(oldsend.fn_sql(201));fn=parse(s.line(65536),i,st,t)
 emit("directory");s.write(oldsend.directory_sql());d=oldsend.parse_directory(s.line(262144))
 emit("effective");old.scalar(s,prior.bool_sql(oldsend.effective(201,t)));s.write(old.RESTORE)
 return oldsend.Receipt(201,st,t,ix,fn),d
def transition(i,b,a):
 stage_ok(i);ck(i!=223 and normalized(b,i-1)==normalized(a,i))
 if i==225:ck(b!=a and b.functions[0][0][28:30]==OLD and a.functions[0][0][28:30]==NEW)
 else:ck(b==a)
 return True
def run(*_):raise ValueError("Held pending actual223 and independently reviewed full closure")
