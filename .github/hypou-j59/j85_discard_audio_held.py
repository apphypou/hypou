"""Held #226 new dormant discard_pending_chat_audio metadata only.
Never call routine, reserve paths, queue jobs, send messages, storage or worker.
Use only after actual225 and full same-run isolated catalog closure.
"""
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
ck=m.ck;sql=ph.enc
STAGES=(223,224,225,226);SIG="public.discard_pending_chat_audio(uuid,uuid,text)"
BODY=[994,"ad65185d0084fdf90fa8006c1f36ccf16677c138d97e52125f9942af79f50d81"]
def stage_ok(i):ck(type(i)is int and i in STAGES)
def stock_sql():
 return sql("SELECT json_build_array('public'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN('anon','authenticated','postgres','service_role')))::text")
@dataclass(frozen=True)
class Stock:
 public:int;owner:int;plpgsql:int;db:int;roles:tuple
def parse_stock(b):
 x=ph.frame(b,16384);ck(type(x)is list and len(x)==5 and all(m.oid(v)for v in x[:4])and x[0]==2200 and x[2]>=12000)
 r=x[4];ck(type(r)is list and len(r)==4 and tuple(q[0]for q in r)==("anon","authenticated","postgres","service_role")and all(type(q)is list and len(q)==2 and m.oid(q[1])for q in r)and len({q[1]for q in r})==4 and dict(r)["postgres"]==x[1]);return Stock(*x[:4],ph.freeze(r))
def row_sql():
 return sql("SELECT json_build_array((SELECT json_build_array(p.oid::bigint,p.pronamespace::bigint,p.proowner::bigint,p.proname::text,p.prorettype::bigint,p.proargtypes::oid[]::bigint[],p.proargnames,p.pronargs,p.pronargdefaults,p.proallargtypes IS NULL,p.proargmodes IS NULL,p.proretset,p.prolang::bigint,p.provolatile::text,p.prosecdef,p.proisstrict,p.proconfig,p.prokind::text,p.proparallel::text,p.proleakproof,p.procost::text,p.prorows::text,p.provariadic::bigint,p.prosupport::oid::bigint,p.protrftypes IS NULL,p.probin IS NULL,p.prosqlbody IS NULL,p.proargdefaults IS NULL,octet_length(convert_to(p.prosrc,'UTF8')),"+ph.digest_sql("p.prosrc")+",p.proacl IS NULL,"+ph.acl_sql("p.proacl")+","+ph.digest_sql("to_jsonb(p)")+") FROM pg_proc p WHERE p.oid=to_regprocedure("+ph.lit(SIG)+")),(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='discard_pending_chat_audio'))::text")
@dataclass(frozen=True)
class Receipt:
 stage:int;stock:Stock;function:tuple|None
def parse_rows(b,i,st):
 stage_ok(i);ck(type(st)is Stock);x=ph.frame(b,32768);ck(type(x)is list and len(x)==2 and type(x[1])is int and x[1]==int(i==226))
 if i!=226:ck(x[0]is None);return Receipt(i,st,None)
 r=x[0];ck(type(r)is list and len(r)==33 and m.oid(r[0])and ph.equal(r[1:28],[st.public,st.owner,"discard_pending_chat_audio",25,[2950,2950,25],["p_conversation_id","p_request_id","p_extension"],3,0,True,True,False,st.plpgsql,"v",True,False,['search_path=""'],"f","u",False,"100","0",0,0,True,True,True,True])and ph.equal(r[28:30],BODY)and r[30]is False and ph.acl(r[31],"f")==m.AUTH and m.sha(r[32]))
 return Receipt(i,st,ph.freeze(r))
def edges(r):
 ck(type(r)is Receipt and type(r.stock)is Stock);stage_ok(r.stage)
 if r.stage<226:ck(r.function is None);return frozenset(),(),()
 st=r.stock;a=(1255,r.function[0],0);n=[];s=[]
 for cl,oid in ((2615,st.public),(2612,st.plpgsql),(1247,25)):
  if not dep.pinned(cl,oid):n.append((*a,cl,oid,0,"n"))
 if not dep.pinned(1260,st.owner):s.append((st.db,*a,1260,st.owner,"o"))
 for role in ("authenticated","service_role"):
  oid=dict(st.roles)[role]
  if not dep.pinned(1260,oid):s.append((st.db,*a,1260,oid,"a"))
 return frozenset({a}),tuple(sorted(n)),tuple(sorted(s))
def effective(i):
 stage_ok(i);out=["NOT EXISTS(SELECT 1 FROM public.background_jobs)","NOT EXISTS(SELECT 1 FROM public.messages)","NOT EXISTS(SELECT 1 FROM storage.objects)","NOT EXISTS(SELECT 1 FROM auth.users)"]
 if i<226:return tuple(out)+("to_regprocedure("+ph.lit(SIG)+") IS NULL",)
 oid=ph.lit(SIG)+"::regprocedure::oid"
 for role in ("public","anon","authenticated","service_role"):
  q=ph.lit(role)+"::name,"+oid+",";out.extend(("has_function_privilege("+q+"'EXECUTE') IS "+str(role in("authenticated","service_role")).lower(),"has_function_privilege("+q+"'EXECUTE WITH GRANT OPTION') IS false"))
  if role!="public":
   extra=" OR has_function_privilege(r.oid,"+oid+",'EXECUTE') IS DISTINCT FROM false"if role=="anon"else""
   out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+oid+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
 return tuple(out)
def labels(i):stage_ok(i);return ("stock","function")+(("edges",)if i==226 else())+("effective_empty",)
def capture(s,i,emit):
 import j61_control as old
 import j63_meta as prior
 stage_ok(i);s.write(old.SCOPE);emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
 emit("function");s.write(row_sql());r=parse_rows(s.line(32768),i,st)
 if i==226:
  emit("edges");k,n,sh=edges(r);s.write(dep.edge_sql(k,st.db));ck(ph.equal(ph.frame(s.line(32768),32768),[[list(v)for v in n],[list(v)for v in sh],[]]))
 emit("effective_empty");old.scalar(s,prior.bool_sql(effective(i)));s.write(old.RESTORE);return r
def directory(r):ck(type(r)is Receipt);return frozenset((v[0],v[1])for v in edges(r)[0])
def bind(r,owner,public,plpgsql,db,roles,d):
 ck(type(r)is Receipt and type(d)is frozenset);st=r.stock;ck((owner,public,plpgsql,db,roles)==(st.owner,st.public,st.plpgsql,st.db,st.roles)and directory(r)<=d);return True
def transition(i,b,a):
 ck(type(i)is int and i in STAGES[1:]and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
 if i==226:ck(b.function is None and a.function is not None and len(edges(a)[0])==1)
 else:ck(b.function is a.function is None and edges(a)==edges(b))
 return True
def run(*_):raise ValueError("Held pending independently reviewed full sterile controller")
