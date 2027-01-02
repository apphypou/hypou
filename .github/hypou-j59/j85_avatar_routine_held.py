"""Held #224 exact two body-only avatar routine changes.
Retains old J79 physical shape/ACL/raw-without-prosrc checks and only projects
the two separately pinned new body byte/digest pairs in same-run comparison.
No SQL execution except metadata reads when independently activated after223.
"""
import json
from dataclasses import replace
import j79_avatar_routines_held as oldfun
import j77_pg_metadata_held as ph
import j77_typed_held as m
ck=m.ck
STAGES=(223,224,225,226)
OLD={0:[353,"381a6b36507204d00141708a59482f62635acdc653abfd13335f3277a041acbe"],3:[91,"13c55a79d7e51b341328e1288fc5833be38dc0233eeb80f26770a627ae2745b1"]}
NEW={0:[444,"9282c70d52031fefe582e04a8307ac5f7cd01c63a790d552fdeb08fe3680301a"],3:[92,"b9d0aefb671e36be934cb5f6229ebe4f300a2c8aa52e255f31661484d20c29f1"]}
def stage_ok(i):ck(type(i)is int and i in STAGES)
def parse(b,i,st):
 stage_ok(i)
 if i==223:return oldfun.parse(b,205,st)
 x=ph.frame(b,65536);ck(type(x)is list and len(x)==6 and type(x[0])is list and len(x[0])==5)
 for k in OLD:
  row=x[0][k];ck(type(row)is list and len(row)==34 and type(row[0])is int and row[0]==k and ph.equal(row[29:31],NEW[k]));row[29:31]=OLD[k]
 norm=oldfun.parse((json.dumps(x,separators=(",",":"))+"\n").encode(),205,st)
 out=[]
 for r in norm:
  k=r[0];out.append(r[:29]+tuple(NEW[k])+r[31:]if k in NEW else r)
 return tuple(out)
def normalized(r,i):
 stage_ok(i);ck(type(r)is oldfun.Receipt and r.stage==205 and len(r.functions)==5 and tuple(v[0]for v in r.functions)==(0,1,2,3,4))
 if i==223:return r
 a=[]
 for v in r.functions:
  k=v[0]
  if k in OLD:ck(v[29:31]==tuple(NEW[k]));a.append(v[:29]+tuple(OLD[k])+v[31:])
  else:a.append(v)
 z=replace(r,functions=tuple(a));ck(oldfun.edges(z)==oldfun.edges(r));return z
def capture(s,i,emit):
 import j61_control as old
 import j63_meta as prior
 stage_ok(i);s.write(old.SCOPE);emit("stock");s.write(oldfun.stock_sql());st=oldfun.parse_stock(s.line(16384))
 emit("functions");s.write(oldfun.fn_sql());f=parse(s.line(65536),i,st)
 emit("effective");old.scalar(s,prior.bool_sql(oldfun.effective(205)));s.write(old.RESTORE)
 return oldfun.Receipt(205,st,f)
def transition(i,b,a):
 stage_ok(i);ck(i!=223 and type(b)is oldfun.Receipt and type(a)is oldfun.Receipt and b.stock==a.stock)
 ck(normalized(b,i-1)==normalized(a,i)and oldfun.edges(b)==oldfun.edges(a))
 if i==224:ck(b!=a and {x[0]for x,y in zip(b.functions,a.functions)if x!=y}==set(OLD))
 else:ck(b==a)
 return True
def run(*_):raise ValueError("Held pending actual223 and exact full capture")
