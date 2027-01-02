"""Held J81 canonical in-memory receipt digest. No serialization leaves process except SHA-256.
Only known fixed receipt classes/ordered field names. A digest on its own proves nothing:
match one newly collected #209 frame to the last independently validated #209
typed+dependency observation within one fresh read-only transaction.
"""
import hashlib,json
from dataclasses import fields
import j78_200_201_held as p
from j61_control import HOLD
def ck(x):
 if x is not True:raise HOLD("J81 handoff not verified")
import j79_avatar_tables_held as tab
import j79_avatar_routines_held as fun
import j79_avatar_trigger_policy_held as trig
import j80_proposal_held as proposal
import j80_chat_table_held as cht
import j80_chat_routines_held as chf
import j80_chat_index_trigger_policy_held as chm
CLASSES={t:tuple(f.name for f in fields(t))for t in (p.Stock,p.Table,p.Receipt,tab.Stock,tab.Table,tab.Receipt,fun.Stock,fun.Receipt,trig.Stock,trig.Receipt,proposal.Stock,proposal.Table,proposal.Receipt,cht.Stock,cht.Table,cht.Receipt,chf.Stock,chf.Receipt,chm.Stock,chm.Receipt)}
def canon(v,depth=0):
 ck(type(depth)is int and 0<=depth<=24);t=type(v);n=depth+1
 if v is None:return ["none"]
 if t is bool:return ["bool",v]
 if t is int:ck(-(2**63)<=v<=2**64-1);return ["int",str(v)]
 if t is str:ck(len(v.encode("utf8"))<=65536);return ["str",v]
 if t is bytes:ck(len(v)<=16384);return ["bytes",v.hex()]
 if t is tuple:
  ck(len(v)<=100000);return ["tuple",[canon(a,n) for a in v]]
 if t is frozenset:
  ck(len(v)<=100000);out=sorted([[encode(canon(a,n))]for a in v]);return ["set",[a[0] for a in out]]
 if t is dict:
  ck(len(v)<=100000 and all(type(k)is tuple for k in v))
  out=sorted((encode(canon(k,n)),canon(x,n)) for k,x in v.items());return ["map",out]
 if t in CLASSES:return ["dt",t.__module__+"."+t.__name__,[[k,canon(getattr(v,k),n)]for k in CLASSES[t]]]
 raise HOLD("Unexpected receipt type")
def encode(v):return json.dumps(v,ensure_ascii=True,separators=(",",":"),allow_nan=False)
def fingerprint(frame):
 ck(type(frame)is tuple and len(frame)==12 and type(frame[0])is int and frame[0]==209 and type(frame[2])is tab.Receipt and type(frame[3])is fun.Receipt and type(frame[4])is trig.Receipt and frame[2].stage==frame[3].stage==frame[4].stage==205 and type(frame[7])is proposal.Receipt and frame[7].stage==207 and type(frame[8])is cht.Receipt and type(frame[9])is chf.Receipt and type(frame[10])is chm.Receipt and frame[8].stage==frame[9].stage==frame[10].stage==209)
 raw=encode(canon(frame)).encode("ascii");ck(0<len(raw)<=16_000_000)
 return hashlib.sha256(b"HYPOU-J81-r209-v1\0"+raw).hexdigest()
def validate_hex(s):
 ck(type(s)is str and len(s)==64 and all(ch in '0123456789abcdef' for ch in s));return s
def verify(frame,sealed):
 ck(fingerprint(frame)==validate_hex(sealed));return True
