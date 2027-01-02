"""Held #221/#223 strict profile signup and item image routine metadata.
No real Auth user, app routines, INSERT, provider, worker, or client invocation.
#221 original body-only and #223 original secured table-returning routine DDL.
Wait for raw220 and exact independently sealed full predecessor.
"""
import os,stat,hashlib
from dataclasses import dataclass
from pathlib import Path
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
ck=m.ck;sql=ph.enc
STAGES=(220,221,222,223)
PINS=[[221,"supabase/migrations/20261115213500_record_terms_on_profile_creation.sql",[881,"499d5d8d016ac134a422aae65456107dc926389666df73bd0184771928d04ca5","b8dcf53c4403ce610aaf942f160f89098e0b6929"],[642,"bb3c79c4539c07ac5023ad83f2ac1567ccac8898264baeee6875ed29fb0c7cea"]],[223,"supabase/migrations/20261116091000_append_item_image.sql",[1183,"f1674f733f415ee419cb6be41ad89b6ee2ab191ae95bdcdf53752311aa48c68d","4df30cbbe9448df4100219d6eaa13f98c5723968"],[712,"f0bc096c73241ad20d2ba3ee7caa45a384706eceb792a5c24f706fb6039e2947"]]]
OLD_BODY=(506,"112ca85427ff0cb5da5b528d8a701438de68f13ecc4a4f4980f4d14a214fc30a")
SIGNUP="public.handle_new_user()";APPEND="public.append_item_image(uuid,text,numeric,numeric,numeric)"
TRIGGER="on_auth_user_created"
def stage_ok(i):ck(type(i)is int and i in STAGES)
def pin(i):ck(type(i)is int and i in (221,223));return PINS[0 if i==221 else 1]
def hashes(b):ck(type(b)is bytes);return [len(b),hashlib.sha256(b).hexdigest(),hashlib.sha1(b"blob "+str(len(b)).encode()+b"\0"+b).hexdigest()]
def admit(i,b):
 q=pin(i);ck(hashes(b)==q[2])
 tag=b"$function$"if i==221 else b"$$";parts=b.split(tag);ck(len(parts)==3 and hashes(parts[1])[:2]==q[3] and b.endswith(b"\n"))
 return b
def read_source(root,i):
 q=pin(i);base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
 f=base/q[1];ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==q[2][0])
 fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
 with os.fdopen(fd,"rb")as stream:
  cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (st.st_dev,st.st_ino,st.st_size)==(cur.st_dev,cur.st_ino,cur.st_size));v=stream.read(st.st_size+1)
 ck(admit(i,v)==v);return v
def stock_sql():
 return sql("SELECT json_build_array('public'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),(SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text,c.relnamespace::bigint) FROM pg_class c WHERE c.oid='auth.users'::regclass),(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN('anon','authenticated','postgres','service_role')))::text")
@dataclass(frozen=True)
class Stock:
 public:int;owner:int;plpgsql:int;db:int;authusers:tuple;roles:tuple
def parse_stock(b):
 x=ph.frame(b,16384);ck(type(x)is list and len(x)==6 and all(m.oid(v)for v in x[:4])and x[0]==2200 and x[2]>=12000)
 a,r=x[4:];ck(type(a)is list and len(a)==5 and all(m.oid(v)for v in a[:3])and a[0]!=a[1]and a[3]=="r"and m.oid(a[4]))
 ck(type(r)is list and len(r)==4 and tuple(v[0]for v in r)==("anon","authenticated","postgres","service_role")and all(type(v)is list and len(v)==2 and m.oid(v[1])for v in r)and len({v[1]for v in r})==4 and dict(r)["postgres"]==x[1])
 return Stock(*x[:4],ph.freeze(a),ph.freeze(r))
def rows_sql():
 want=",".join("("+str(i)+","+ph.lit(v)+")"for i,v in enumerate((SIGNUP,APPEND)))
 return sql("WITH w(i,sig) AS (VALUES "+want+"), f AS (SELECT w.i,p.* FROM w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)), t AS (SELECT g.* FROM pg_trigger g WHERE g.tgrelid='auth.users'::regclass AND (g.tgname="+ph.lit(TRIGGER)+" OR g.tgfoid=to_regprocedure("+ph.lit(SIGNUP)+"))) SELECT json_build_array("
  "(SELECT COALESCE(json_agg(json_build_array(f.i,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proallargtypes::bigint[],CASE WHEN f.proargmodes IS NULL THEN NULL ELSE ARRAY(SELECT x::text FROM unnest(f.proargmodes)x) END,f.proargnames,f.pronargs,f.pronargdefaults,f.proargdefaults IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'i'-'prosrc'")+") ORDER BY f.i),'[]'::json) FROM f),"
  "json_build_array((SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='handle_new_user'),(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='append_item_image')),"
  "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgname::text,g.tgrelid::bigint,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgparentid::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual IS NULL,g.tgoldtable::text,g.tgnewtable::text,pg_get_triggerdef(g.oid,false),"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json) FROM t g))::text")
@dataclass(frozen=True)
class Receipt:
 stage:int;stock:Stock;functions:tuple;trigger:tuple
def parse_rows(b,i,st):
 stage_ok(i);ck(type(st)is Stock);x=ph.frame(b,65536);present=i>=223;ck(type(x)is list and len(x)==3 and ph.equal(x[1],[1,int(present)])and type(x[0])is list and len(x[0])==1+int(present))
 fs=x[0]
 for k,r in enumerate(fs):
  ck(type(r)is list and len(r)==34 and type(r[0])is int and r[0]==k and m.oid(r[1]))
  if k==0:
   expect=[st.public,st.owner,"handle_new_user",2279,[],None,None,None,0,0,True,False,st.plpgsql,"v",True,False,["search_path=public"],"f","u",False,"100","0",0,0,True,True,True]
   body=list(OLD_BODY if i==220 else pin(221)[3]);acl=m.USER
  else:
   expect=[st.public,st.owner,"append_item_image",2249,[2950,25,1700,1700,1700],[2950,25,1700,1700,1700,2950,23],["i","i","i","i","i","t","t"],["p_item_id","p_image_url","p_focal_x","p_focal_y","p_focal_scale","id","position"],5,0,True,True,st.plpgsql,"v",False,False,['search_path=""'],"f","u",False,"100","1000",0,0,True,True,True]
   body=pin(223)[3];acl=m.AUTH
  ck(ph.equal(r[2:29],expect)and ph.equal(r[29:31],body)and r[31]is False and ph.acl(r[32],"f")==acl and m.sha(r[33]))
 ck(len({r[1]for r in fs})==len(fs));t=x[2];ck(type(t)is list and len(t)==1 and type(t[0])is list and len(t[0])==21);t=t[0]
 ck(m.oid(t[0])and ph.equal(t[1:20],[TRIGGER,st.authusers[0],fs[0][1],5,"O",False,0,0,0,0,False,False,0,[],"",True,None,None,"CREATE TRIGGER on_auth_user_created AFTER INSERT ON auth.users FOR EACH ROW EXECUTE FUNCTION public.handle_new_user()"])and m.sha(t[20]))
 return Receipt(i,st,ph.freeze(fs),ph.freeze(t))
def edges(r):
 ck(type(r)is Receipt);stage_ok(r.stage);st=r.stock;keys=set();n=[];s=[]
 for k,f in enumerate(r.functions):
  a=(1255,f[1],0);keys.add(a)
  for cl,oid in ((2615,st.public),(2612,st.plpgsql)):
   if not dep.pinned(cl,oid):n.append((*a,cl,oid,0,"n"))
  if not dep.pinned(1260,st.owner):s.append((st.db,*a,1260,st.owner,"o"))
  for role in (("anon","authenticated","service_role")if k==0 else("authenticated","service_role")):
   oid=dict(st.roles)[role]
   if not dep.pinned(1260,oid):s.append((st.db,*a,1260,oid,"a"))
 a=(2620,r.trigger[0],0);keys.add(a);n.extend(((*a,1259,st.authusers[0],0,"a"),(*a,1255,r.functions[0][1],0,"n")))
 ck(len(keys)==(3 if r.stage==223 else 2)and len(set(n))==len(n)and len(set(s))==len(s))
 return frozenset(keys),tuple(sorted(n)),tuple(sorted(s))
def effective(i):
 stage_ok(i);out=["NOT EXISTS(SELECT 1 FROM auth.users)","NOT EXISTS(SELECT 1 FROM public.profiles)","NOT EXISTS(SELECT 1 FROM public.items)","NOT EXISTS(SELECT 1 FROM public.item_images)"]
 for signature,roles in ((SIGNUP,("anon","authenticated","service_role")),(APPEND,("authenticated","service_role"))):
  if signature==APPEND and i<223:out.append("to_regprocedure("+ph.lit(signature)+") IS NULL");continue
  oid=ph.lit(signature)+"::regprocedure::oid"
  for role in ("public","anon","authenticated","service_role"):
   q=ph.lit(role)+"::name,"+oid+","
   out.extend(("has_function_privilege("+q+"'EXECUTE') IS "+str(role in roles).lower(),"has_function_privilege("+q+"'EXECUTE WITH GRANT OPTION') IS false"))
   if role!="public":
    extra=" OR has_function_privilege(r.oid,"+oid+",'EXECUTE') IS DISTINCT FROM false"if role not in roles else""
    out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+oid+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
 return tuple(out)
def labels(i):stage_ok(i);return ("stock","rows","edges","effective_empty")
def capture(s,i,emit):
 import j61_control as old
 import j63_meta as prior
 stage_ok(i);s.write(old.SCOPE)
 emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
 emit("rows");s.write(rows_sql());r=parse_rows(s.line(65536),i,st)
 emit("edges");k,n,sh=edges(r);s.write(dep.edge_sql(k,st.db));x=ph.frame(s.line(65536),65536);ck(ph.equal(x,[[list(v)for v in n],[list(v)for v in sh],[]]))
 emit("effective_empty");old.scalar(s,prior.bool_sql(effective(i)));s.write(old.RESTORE);return r
def directory(r):
 ck(type(r)is Receipt);return frozenset({(1255,r.functions[1][1])})if r.stage==223 else frozenset()
def bind(r,owner,public,plpgsql,db,roles,auth_users,full_dir,trigger_dir):
 ck(type(r)is Receipt and type(full_dir)is frozenset and type(trigger_dir)is tuple)
 st=r.stock;ck((owner,public,plpgsql,db,roles)==(st.owner,st.public,st.plpgsql,st.db,st.roles)and auth_users==st.authusers and (1259,st.authusers[0])in full_dir and all((1255,f[1])in full_dir for f in r.functions))
 want=(r.trigger[0],st.authusers[0],r.functions[0][1],0,r.trigger[20]);ck(want in trigger_dir)
 return True
def transition(i,b,a):
 ck(type(i)is int and i in STAGES[1:]and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock and b.trigger==a.trigger)
 if i==221:
  x,y=b.functions[0],a.functions[0];ck(len(b.functions)==len(a.functions)==1 and x[:29]==y[:29]and x[29:31]!=y[29:31]and x[31:]==y[31:]and edges(a)==edges(b))
 elif i==222:ck(a.functions==b.functions and edges(a)==edges(b))
 else:
  ck(len(a.functions)==2 and b.functions==a.functions[:1]and len(edges(a)[0]-edges(b)[0])==1)
 return True
def run(*_):raise ValueError("HELD until actual220 and exact full independently reviewed closure")
