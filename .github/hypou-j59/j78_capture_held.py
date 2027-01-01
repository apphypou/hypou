"""Held J78 sterile capture. Independent dual evidence: constant whole-catalog
complement and typed exceptions, plus logical delta, exact current+prior buckets,
eight storage policy physical identities, catalog/schema/ACL, disposable only.
No product/user data, providers, application DML or callbacks.
"""
import json,re
from pathlib import Path
import j61_control as old
import j61_catalog as cat
import j63_meta as prior
import j64_ext as ext
import j75_capture as old75
import j75_inherited as inc
import j77_pg_metadata_held as physical
import j77_typed_held as typed
import j78_200_201_held as p
import j78_complement_held as comp
import stock
ck=comp.ck
def label_trace():return ("sterile","catalog","complement","storage_identity","bucket_inverses","role_ext","message_identity")+tuple("typed_"+s for s in p.labels())
def valid_pin(x,n):return type(x)is str and len(x)==n and all(c in "0123456789abcdef"for c in x)
def seal_args(md5,pair,media,cleanup,avatar,bucket):
 ck(valid_pin(md5,32)and valid_pin(bucket,64)and all(type(v)is tuple and len(v)==2 for v in (pair,media,cleanup,avatar)))
 ids=pair+media+cleanup+avatar;ck(len(set(ids))==8 and all(typed.oid(v)for v in ids))
 keys=old75.m65.NEW_STORAGE+old75.h68.ADD+old75.c72.cleanup_keys(175)+old75.extra.AVATAR_KEYS
 names=tuple(k[2]for k in keys);ck(len(set(names))==8 and all(type(n)is str and 1<=len(n)<=256 for n in names) and not(set(names)&old75.r65.LEGACY_EXCLUDES))
 return tuple(zip(names,ids)),md5,bucket
def binding_sql(bind):
 clauses=" OR ".join("(p.polname="+old75.shape.lit(n)+" AND p.oid="+str(v)+"::oid)"for n,v in bind)
 omit=",".join(old75.shape.lit(n)for n in sorted(old75.r65.LEGACY_EXCLUDES))
 return ("SELECT json_build_array((SELECT count(*) FROM pg_policy p WHERE p.polrelid='storage.objects'::regclass AND ("+clauses+")),(SELECT md5(coalesce(jsonb_agg(to_jsonb(p) ORDER BY p.oid)::text,'[]')) FROM pg_policy p WHERE p.polrelid='storage.objects'::regclass AND p.polname NOT IN ("+omit+") AND NOT ("+clauses+")))::text;\n").encode("utf8")
def capture(s,stage,readonly,md5,pair,media,cleanup,avatar,bucket,pkg,emit):
 p.stage_ok(stage);ck(type(readonly)is bool and type(pkg)is tuple and len(pkg)==2 and type(pkg[0])is int and 0<pkg[0]<=67108864 and valid_pin(pkg[1],64))
 bind,_,_=seal_args(md5,pair,media,cleanup,avatar,bucket)
 emit("sterile");s.write(old.SCOPE);inc.sterile187(s,readonly);old.scalar(s,inc.j62.ABSENCE)
 old.scalar(s,b"SELECT NOT EXISTS(SELECT 1 FROM private.signup_limits);\n")
 emit("catalog");fs=cat.frames();ck(type(fs)is tuple and len(fs)==1);q,limit=fs[0];s.write(q);logical=cat.parse((s.line(limit),))
 emit("complement");s.write(comp.QUERY);complement=comp.parse(s.line(comp.CAP))
 emit("storage_identity");s.write(binding_sql(bind));sr=physical.frame(s.line(256),256);ck(physical.equal(sr,[8,md5]))
 emit("bucket_inverses");vals=[]
 for key,sql in (("current",old.BUCKET_SQL),("prior",old75.h68.BUCKET_PRIOR_SQL),("old",old75.h68.BUCKET_LEGACY_SQL)):
  s.write(sql);out=s.line(72);ck(re.fullmatch(rb"BUCKET:[0-9a-f]{64}\n",out)is not None);vals.append(out)
 ck(vals[0]==b"BUCKET:"+bucket.encode("ascii")+b"\n" and len(set(vals))==3)
 emit("role_ext");s.write(stock.QUERY);st=s.line(71);ck(re.fullmatch(rb"stock:[0-9a-f]{64}\n",st)is not None)
 s.write(inc.j62.EXTENSIONS);ex=s.line(69);ck(re.fullmatch(rb"EXT:[0-9a-f]{64}\n",ex)is not None)
 emit("message_identity");s.write(b"SELECT json_build_array(c.oid::bigint,c.reltype::bigint)::text FROM pg_class c WHERE c.oid='public.messages'::regclass AND c.relkind='r';\n")
 ids=physical.frame(s.line(256),256);ck(type(ids)is list and len(ids)==2 and all(typed.oid(i)for i in ids))
 s.write(old.RESTORE)
 pr,d=p.capture(s,stage,*ids,lambda v:emit("typed_"+v));ck(type(pr)is p.Receipt and pr.stage==stage and type(d)is frozenset and len(d)>0)
 return (stage,pr,d,complement,logical,(bind,md5,tuple(vals)),(st,ex,tuple(ids)),pkg)
def delta(i,b,a):
 ck(type(i)is int and i in p.ORDINALS and type(b)is tuple and type(a)is tuple and len(b)==len(a)==8 and b[0]==i-1 and a[0]==i)
 ck(p.transition(i,b[1],a[1],b[2],a[2])and p.logical_delta(i,b[4],a[4])and comp.same(b[3],a[3])and b[5:]==a[5:])
 return True
def run(*args,**kwargs):raise old.HOLD("HELD; no 199 or active controller without genuine receipts")