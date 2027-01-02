"""Held exact 208–209 chat media routine metadata; no function invocation or SQL runner."""
import hashlib,json
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
ck=m.ck;sql=ph.enc
BOD={208:{"private.lock_chat_media_path":[85,"bf9a9687b3f4586ddf509f3f83586bba66bbb495093f57d6105f0efce5a56dc4"],"public.reserve_chat_media_cleanup":[363,"78e77642605ca608c1548cc3fdab6cd192ec08d2c10c6bef35adac6047ea9a94"],"private.require_available_chat_media_path":[233,"6eaa986555df01f52fd3686fd0138d59783ce763fa66ee5a7f46c7dbf478aeb6"],"private.guard_chat_media_reference":[209,"8dd084dad71d4b90f77dd64194e9f621d5d908f8e06c23d0297622c26e0af356"],"private.guard_chat_media_upload":[148,"579cb04d4092575230cc358902da658d34c464f131098fc04a1dedf7e8459082"]},209:{"private.guard_chat_media_reference":[505,"3077fe789e171375079bbf9782d9c4d2449eb5ee4b7d70e6ce027793c4fffe8c"],"public.can_delete_private_chat_media":[293,"31ed99e1705368d45ca8b2d2f479adf0d976787ca59d0f924e948fa339d8b91a"]}}
NAME=["private.lock_chat_media_path","public.reserve_chat_media_cleanup","private.require_available_chat_media_path","private.guard_chat_media_reference","private.guard_chat_media_upload","public.can_delete_private_chat_media"]
SIG=["private.lock_chat_media_path(text)","public.reserve_chat_media_cleanup(text)","private.require_available_chat_media_path(text)","private.guard_chat_media_reference()","private.guard_chat_media_upload()","public.can_delete_private_chat_media(text)"]
OWNER=m.grants(("postgres",),("EXECUTE",));SERVICE=m.grants(("postgres","service_role"),("EXECUTE",))
def which(st):
 ck(type(st)is int and 205<=st<=209);return ()if st<208 else tuple(range(5))if st==208 else tuple(range(6))
def spec(key,stage):
 ck(key in which(stage));name=NAME[key];pub=key in (1,5);arg=key not in (3,4);langsql=key==0
 body=BOD[209 if stage==209 and key in(3,5)else 208][name]
 acl=SERVICE if key==1 else m.AUTH if key==5 else OWNER
 res=16 if key in(1,5)else 2279 if key in(3,4)else 2278
 return name,pub,arg,langsql,body,acl,res
def fn_sql():
 want=",".join("("+str(i)+","+ph.lit(v)+")"for i,v in enumerate(SIG))
 counts=",".join("(SELECT count(*) FROM pg_proc p WHERE p.pronamespace="+ph.lit(n.split(".")[0])+"::regnamespace AND p.proname="+ph.lit(n.split(".")[1])+")"for n in NAME)
 return sql("WITH w(i,sig) AS (VALUES "+want+"), f AS(SELECT w.i,p.* FROM w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT json_build_array("
      "(SELECT COALESCE(json_agg(json_build_array(f.i,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,f.proargdefaults IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'i'-'prosrc'")+") ORDER BY f.i),'[]'::json) FROM f),"
      +counts+")::text")
@dataclass(frozen=True)
class Stock:
 pub:int;private:int;owner:int;sql:int;plpgsql:int;db:int;svc:int;auth:int
def parse(b,i,st):
 ids=which(i);ck(type(st)is Stock and all(m.oid(v) for v in(st.pub,st.private,st.owner,st.sql,st.plpgsql,st.db,st.svc,st.auth))and st.pub==2200 and st.sql==14 and st.plpgsql>=12000 and st.private>=12000)
 x=ph.frame(b,65536);ck(type(x)is list and len(x)==7 and ph.equal(x[1:],[int(k in ids)for k in range(6)]));a=x[0];ck(type(a)is list and len(a)==len(ids))
 out=[]
 for key,r in zip(ids,a):
  name,pub,arg,langsql,body,acl,res=spec(key,i)
  ck(type(r)is list and len(r)==34 and type(r[0])is int and r[0]==key and m.oid(r[1]) and ph.equal(r[2:29],[st.pub if pub else st.private,st.owner,name.split(".")[1],res,[25]if arg else[],["p_path"]if arg else None,int(arg),0,True,True,False,st.sql if langsql else st.plpgsql,"v",True,False,["search_path=\"\""],"f","u",False,"100","0",0,0,True,True,True,True]) and ph.equal(r[29:31],body)and r[31]is False and ph.acl(r[32],"f")==acl and m.sha(r[33]))
  out.append(ph.freeze(r))
 ck(len({r[1]for r in out})==len(out));return tuple(out)
def effective(i):
 out=[]
 for k in which(i):
  ref=ph.lit(SIG[k])+"::regprocedure::oid";allowed={v[0]for v in spec(k,i)[5]}
  for role in ("public","anon","authenticated","service_role"):
   oid=ph.lit(role)+"::name";out.extend(("has_function_privilege("+oid+","+ref+",'EXECUTE') IS "+str(role in allowed).lower(),"has_function_privilege("+oid+","+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
  for role in ("anon","authenticated","service_role"):
   denied=" OR has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false"if role not in allowed else""
   out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+denied+"))")
 return tuple(out)
def transition(i,b,a):
 ck(i in (206,207,208,209)and type(b)is tuple and type(a)is tuple and tuple(r[0]for r in b)==which(i-1)and tuple(r[0]for r in a)==which(i))
 prev=dict((r[0],r)for r in b);new=dict((r[0],r)for r in a)
 for k,r in prev.items():
  if i==209 and k==3:ck(new[k][:29]==r[:29]and new[k][29:31]!=r[29:31]and new[k][31:]==r[31:])
  else:ck(new[k]==r)
 ck(not({r[1] for r in b}&{new[k][1]for k in new.keys()-prev.keys()}));return True

def stock_sql():
 return sql("SELECT json_build_array('public'::regnamespace::oid::bigint,'private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='sql'),(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),'service_role'::regrole::oid::bigint,'authenticated'::regrole::oid::bigint)::text")
def parse_stock(b):
 x=ph.frame(b,16384);ck(type(x)is list and len(x)==8 and all(m.oid(v)for v in x)and x[0]==2200 and x[1]>=12000 and x[3]==14 and x[4]>=12000 and x[6]>=12000 and x[7]>=12000 and len({x[2],x[6],x[7]})==3)
 return Stock(*x)
@dataclass(frozen=True)
class Receipt:
 stage:int;stock:Stock;functions:tuple
def capture(s,i,emit):
 import j61_control as old
 import j63_meta as prior
 which(i);s.write(old.SCOPE);emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
 emit("functions");s.write(fn_sql());f=parse(s.line(65536),i,st)
 emit("effective");pred=effective(i)
 if pred:old.scalar(s,prior.bool_sql(pred))
 else:old.scalar(s,b"SELECT true;\n")
 s.write(old.RESTORE);return Receipt(i,st,f)
def labels():return ("stock","functions","effective")
def edges(r):
 ck(type(r)is Receipt and type(r.stock)is Stock and tuple(x[0]for x in r.functions)==which(r.stage));st=r.stock;normal=[];shared=[];keys=set()
 for row in r.functions:
  n,oid=row[:2];ck(type(n)is int and m.oid(oid));key=(1255,oid,0);ck(key not in keys);keys.add(key)
  name,pub,arg,langsql,body,acl,res=spec(n,r.stage)
  for cl,ob in ((2615,st.pub if pub else st.private),(2612,st.sql if langsql else st.plpgsql),(1247,res)) + (((1247,25),)if arg else()):
   if not dep.pinned(cl,ob):normal.append((*key,cl,ob,0,"n"))
  if not dep.pinned(1260,st.owner):shared.append((st.db,*key,1260,st.owner,"o"))
  for role,oid in (("service_role",st.svc),("authenticated",st.auth)):
   if role in {v[0]for v in acl} and not dep.pinned(1260,oid):shared.append((st.db,*key,1260,oid,"a"))
 return frozenset(keys),tuple(sorted(normal)),tuple(sorted(shared))
def delta(i,b,a):
 ck(type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
 ck(transition(i,b.functions,a.functions));return True

def run(*_):raise ValueError("Held pending complete same-run catalog closure; no SQL runner")
