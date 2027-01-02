"""Held exact #217 item staged-cleanup metadata, #216–220.
No app function invocation, provider, client, worker or top-level historical INSERT.
Use only in an independently reviewed sterile same-run actual216 bridge.
"""
import hashlib,os,stat
from pathlib import Path
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
import j77_profile_view_held as lit
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
ck=m.ck;sql=ph.enc
STAGES=(216,217,218,219,220)
PATH="supabase/migrations/20261108005000_queue_abandoned_item_uploads.sql"
FULL=(2000,"aede1d8f260b1c1eaebebfcad1dab111b1f13ab97526550d0c3762d8cbcadf43","18e81eadf6e2a0bed932929a02eca9e9841b93b9")
DERIVED=(1483,"cce4c478f75e0e6b650f4628e1a98680a81780000d70be368ad0b8df0c624409","94d0e9fa0021f3bc991ef8c113f0b136b4d8415a")
OMISSION=(502,"8785cd5c59e77b2c6c5a05438e9958121f173ba664089abb734485aa9f086b4e","d637b9a35c488f290b530354d647733058f0758b")
BODY=((322,"efece19189cfeeaed25d053aabfd656a239497e5128d1c3d99f5e7c7e4a8b5ad"),(463,"3f2e50cd6cf55c999ddf1754377d0dfa670ec1b30f28d048bffa4bf74965d891"))
NAMES=("is_staged_item_media_path","queue_staged_item_media_cleanup")
SIGS=("private.is_staged_item_media_path(text,text)","private.queue_staged_item_media_cleanup()")
NAME=NAMES[1]
ACL=m.grants(("postgres",),("EXECUTE",));CL,PROC,TR=1259,1255,2620
def stage_ok(i):ck(type(i)is int and i in STAGES)
def active(i):stage_ok(i);return i>=217
def hashes(v):
    ck(type(v)is bytes);return (len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest())
def admit(i,v):
    ck(type(i)is int and i==217 and hashes(v)==FULL and v.startswith(b"BEGIN;\n")and v.endswith(b"COMMIT;\n"))
    lines=v.splitlines(keepends=True);ck(len(lines)==50 and all(x.endswith(b"\n")for x in lines))
    omit=b"".join(lines[37:49]);ck(hashes(omit)==OMISSION and omit.startswith(b"INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)\nSELECT\n")and omit.endswith(b"ON CONFLICT (dedupe_key) DO NOTHING;\n\n"))
    d=b"".join(lines[1:37]);ck(hashes(d)==DERIVED and len(d.split(b"$$"))==5)
    ck(tuple((len(x),hashlib.sha256(x).hexdigest())for x in d.split(b"$$")[1::2])==BODY)
    return d
def read_source(root,i):
    ck(type(i)is int and i==217);base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
    f=base/PATH;ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==FULL[0])
    fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
    with os.fdopen(fd,"rb")as stream:
        cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,FULL[0]));v=stream.read(FULL[0]+1)
    ck(len(v)==FULL[0]);admit(i,v);return v
def stock_sql():
    return sql("SELECT json_build_array('private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_language WHERE lanname='sql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),"
      "(SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relkind::text) FROM pg_class c WHERE c.oid='storage.objects'::regclass),"
      "(SELECT json_agg(json_build_array(a.attname::text,a.attrelid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY a.attname::text COLLATE \"C\") FROM pg_attribute a WHERE a.attrelid='storage.objects'::regclass AND a.attname IN('bucket_id','name')),"
      "(SELECT json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) FROM pg_operator o WHERE o.oid=98),(SELECT json_build_array(t.oid::bigint,t.typelem::bigint,t.typcollation::bigint) FROM pg_type t WHERE t.oid=1009))::text")
@dataclass(frozen=True)
class Stock:
    namespace:int;owner:int;plpgsql:int;langsql:int;db:int;relation:tuple;attrs:tuple
def parse_stock(b):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==9 and all(m.oid(v)for v in x[:5])and x[0]>=12000 and x[2]>=12000 and x[3]==14)
    r,a,op,typ=x[5:];ck(type(r)is list and len(r)==4 and all(m.oid(v)for v in r[:3])and r[3]=="r")
    ck(type(a)is list and len(a)==2 and all(type(v)is list and len(v)==7 for v in a)and tuple(v[0]for v in a)==("bucket_id","name"))
    ck(all(type(v[1])is int and v[1]==r[0]and type(v[2])is int and 1<=v[2]<=1600 and ph.equal(v[3:],[25,-1,100,False])for v in a)and a[0][2]!=a[1][2])
    ck(ph.equal(op,[98,67,25,25,16])and ph.equal(typ,[1009,25,100]));return Stock(*x[:5],ph.freeze(r),ph.freeze(a))
def rows_sql():
    wanted=",".join("("+str(i)+","+ph.lit(v)+")"for i,v in enumerate(SIGS))
    return sql("WITH w(i,sig) AS (VALUES "+wanted+"), f AS (SELECT w.i,p.* FROM w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)), t AS (SELECT g.* FROM pg_trigger g WHERE g.tgname="+ph.lit(NAME)+") SELECT json_build_array("
      "(SELECT COALESCE(json_agg(json_build_array(f.i,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,f.proargdefaults IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'i'")+") ORDER BY f.i),'[]'::json) FROM f),"
      "json_build_array("+",".join("(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='private'::regnamespace AND p.proname="+ph.lit(v)+")"for v in NAMES)+"),"
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgname::text,g.tgrelid::bigint,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgparentid::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual::text,g.tgoldtable::text,g.tgnewtable::text,pg_get_triggerdef(g.oid,false),"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json) FROM t g))::text")
def condition(s,st):
    ck(type(s)is str and 0<len(s)<=8192 and type(st)is Stock)
    n=p.parse_node(s);d=raw.start_fields(n,"SCALARARRAYOPEXPR","opno opfuncid hashfuncid negfuncid useOr inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":"98","opfuncid":"67","hashfuncid":"0","negfuncid":"0","useOr":"true","inputcollid":"100","location":"@source-offset"})
    a,b=evo.listof(d["args"]);x=st.attrs[0];evo.var(a,2,evo.Col(x[2],x[0],25,"text",-1,100))
    v=raw.start_fields(b,"ARRAYEXPR","array_typeid array_collid element_typeid elements multidims location")
    ck({k:x for k,x in v.items()if k!="elements"}=={"array_typeid":"1009","array_collid":"100","element_typeid":"25","multidims":"false","location":"@source-offset"})
    first,second=evo.listof(v["elements"]);lit.literal(first,"item-images");lit.literal(second,"item-videos")
def defn():
    return "CREATE TRIGGER "+NAME+" AFTER INSERT ON storage.objects FOR EACH ROW WHEN ((new.bucket_id = ANY (ARRAY['item-images'::text, 'item-videos'::text]))) EXECUTE FUNCTION private."+NAME+"()"
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;functions:tuple;trigger:tuple|None
def parse_rows(b,i,st):
    ck(type(st)is Stock);now=active(i);x=ph.frame(b,65536);ck(type(x)is list and len(x)==3 and ph.equal(x[1],[int(now),int(now)]))
    if not now:ck(ph.equal(x,[[],[0,0],[]]));return Receipt(i,st,(),None)
    f,t=x[0],x[2];ck(type(f)is list and len(f)==2)
    for k,r in enumerate(f):
        helper=k==0;ck(type(r)is list and len(r)==34 and type(r[0])is int and r[0]==k and m.oid(r[1]))
        ck(ph.equal(r[2:29],[st.namespace,st.owner,NAMES[k],16 if helper else 2279,[25,25]if helper else[],["p_bucket","p_path"]if helper else None,2 if helper else 0,0,True,True,False,st.langsql if helper else st.plpgsql,"i"if helper else"v",not helper,False,['search_path=""'],"f","u",False,"100","0",0,0,True,True,True,True])and ph.equal(r[29:31],list(BODY[k]))and r[31]is False and ph.acl(r[32],"f")==ACL and m.sha(r[33]))
    ck(f[0][1]!=f[1][1])
    ck(type(t)is list and len(t)==1 and type(t[0])is list and len(t[0])==21);t=t[0]
    ck(m.oid(t[0])and ph.equal(t[1:16],[NAME,st.relation[0],f[1][1],5,"O",False,0,0,0,0,False,False,0,[],""]))
    condition(t[16],st);ck(t[17]is None and t[18]is None and t[19]==defn()and m.sha(t[20]))
    return Receipt(i,st,ph.freeze(f),ph.freeze(t))
def edges(r):
    ck(type(r)is Receipt and type(r.stock)is Stock)
    if not active(r.stage):ck(r.functions==()and r.trigger is None);return frozenset(),(),()
    ck(type(r.functions)is tuple and len(r.functions)==2 and all(type(v)is tuple and m.oid(v[1])for v in r.functions)and type(r.trigger)is tuple and m.oid(r.trigger[0])and r.trigger[3]==r.functions[1][1])
    st=r.stock;keys=set();normal=[];shared=[]
    for k,f in enumerate(r.functions):
        z=(PROC,f[1],0);keys.add(z)
        for cl,oid in ((2615,st.namespace),(2612,st.langsql if k==0 else st.plpgsql),(1247,16 if k==0 else 2279)):
            if not dep.pinned(cl,oid):normal.append((*z,cl,oid,0,"n"))
        if not dep.pinned(1260,st.owner):shared.append((st.db,*z,1260,st.owner,"o"))
    t=(TR,r.trigger[0],0);keys.add(t);normal.extend(((*t,PROC,r.functions[1][1],0,"n"),(*t,CL,st.relation[0],0,"a"),(*t,CL,st.relation[0],st.attrs[0][2],"n")))
    ck(len(keys)==3 and len(set(normal))==len(normal)and len(set(shared))==len(shared))
    return frozenset(keys),tuple(sorted(normal)),tuple(sorted(shared))
def parse_edges(b,r):
    k,n,s=edges(r);x=ph.frame(b,65536);ck(ph.equal(x,[[list(v)for v in n],[list(v)for v in s],[]]));return True
def zero_effective(i):
    stage_ok(i);out=["NOT EXISTS(SELECT 1 FROM public.background_jobs)","NOT EXISTS(SELECT 1 FROM storage.objects)","NOT EXISTS(SELECT 1 FROM public.item_images)","NOT EXISTS(SELECT 1 FROM public.item_videos)","NOT EXISTS(SELECT 1 FROM auth.users)"]
    if active(i):
        for sig in SIGS:
            ref=ph.lit(sig)+"::regprocedure::oid"
            for role in ("public","anon","authenticated","service_role"):
                q=ph.lit(role)+"::name";out.extend(("has_function_privilege("+q+","+ref+",'EXECUTE') IS false","has_function_privilege("+q+","+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
            for role in ("anon","authenticated","service_role"):
                out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false OR has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false))")
    return tuple(out)
def directory(r):
    ck(type(r)is Receipt);ks=edges(r)[0]
    return frozenset((v[0],v[1])for v in ks if v[0]==PROC)
def bind(r,owner,private,plpgsql,langsql,db,storage,attrs,allDir):
    ck(type(r)is Receipt and type(attrs)is dict and type(allDir)is frozenset and all(type(v)is int for v in (owner,private,plpgsql,langsql,db,storage)))
    st=r.stock;ck((owner,private,plpgsql,langsql,db,storage)==(st.owner,st.namespace,st.plpgsql,st.langsql,st.db,st.relation[0]))
    ck(attrs=={v[0]:tuple(v[2:6])for v in st.attrs}and (1259,storage)in allDir and directory(r)<=allDir)
    return True
def project_trigger_dir(r,trigger_dir):
    ck(type(r)is Receipt and type(trigger_dir)is tuple and len(trigger_dir)>=1 and all(type(q)is tuple and len(q)==4 and all(m.oid(v)for v in q[:3])and q[1]==r.stock.relation[0]and m.sha(q[3])for q in trigger_dir))
    ck(tuple(sorted(trigger_dir,key=lambda v:v[0]))==trigger_dir and len({q[0]for q in trigger_dir})==len(trigger_dir))
    if not active(r.stage):return trigger_dir
    t=r.trigger;want=(t[0],t[2],t[3],t[20]);ck(want in trigger_dir)
    return tuple(v for v in trigger_dir if v!=want)
def transition(i,b,a):
    ck(type(i)is int and i in STAGES[1:]and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
    if i==217:ck(b.functions==()and b.trigger is None and len(a.functions)==2 and a.trigger is not None and len(edges(a)[0])==3)
    else:ck(b.functions==a.functions and b.trigger==a.trigger and edges(b)==edges(a))
    return True
def labels(i):
    stage_ok(i);return ("stock","rows")+(("edges",)if active(i)else())+("effective_empty",)
def capture(s,i,emit):
    import j61_control as old
    import j63_meta as prior
    stage_ok(i);s.write(old.SCOPE)
    emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
    emit("rows");s.write(rows_sql());r=parse_rows(s.line(65536),i,st)
    if active(i):
        emit("edges");keys,_,_=edges(r);s.write(dep.edge_sql(keys,st.db));parse_edges(s.line(65536),r)
    emit("effective_empty");old.scalar(s,prior.bool_sql(zero_effective(i)));s.write(old.RESTORE);return r
def run(*_):raise ValueError("Held until actual216 and full independently reviewed sterile controller")
