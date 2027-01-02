"""Held #222 exact trade-event metadata. No actual SQL, function call, client, worker or provider.
Only an independently verified actual220 predecessor may admit the wrapper-stripped source.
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
import j68_predicates as pred
ck=m.ck;sql=ph.enc
STAGES=(220,221,222,223)
PATH="supabase/migrations/20261116090000_record_trade_completion_from_match.sql"
FULL=(920,"c102523be2631e7cea3ac39386671bce92df905d9bb0bbf86c92a96886e2a291","b3c0dfd353a5775ab5ea6d1aa25bcd15a4a3f2a8")
DERIVED=(905,"1e717f77053a237a97ff32d0793c680b6c15a76f40980ec97974fc070aca56ef","77027f653b857c7bb58ffb6cc268c6a8a927762e")
BODY=(282,"ee6c84f92c027c4cbf59808e02621e00963479a18f660c48e2a281b8834cf85f")
NAME="record_trade_completion_event";SIG="private."+NAME+"()"
PKEY="Users can record their own product events";KEY=("public","product_events",PKEY)
RELS=("public.matches","public.product_events")
ATTRS=((RELS[0],"status",6,25,100),(RELS[1],"user_id",2,2950,0),(RELS[1],"event_name",5,25,100))
ACL=m.grants(("postgres",),("EXECUTE",));CL,PROC,TR,POL,ROLE=1259,1255,2620,3256,1260
OLD_EXPR="(( SELECT auth.uid() AS uid) = user_id)"
NEW_EXPR="((auth.uid() = user_id) AND (event_name <> 'trade_completed'::text))"
TR_DEF="CREATE TRIGGER "+NAME+" AFTER UPDATE ON public.matches FOR EACH ROW WHEN (((old.status IS DISTINCT FROM new.status) AND (new.status = 'completed'::text))) EXECUTE FUNCTION "+SIG
def stage_ok(i):ck(type(i)is int and i in STAGES)
def active(i):stage_ok(i);return i>=222
def hashes(v):
    ck(type(v)is bytes);return (len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest())
def admit(i,v):
    ck(type(i)is int and i==222 and hashes(v)==FULL and v.startswith(b"BEGIN;\n")and v.endswith(b"COMMIT;\n"))
    d=v[7:-8];ck(hashes(d)==DERIVED and len(d.split(b"$$"))==3 and (len(d.split(b"$$")[1]),hashlib.sha256(d.split(b"$$")[1]).hexdigest())==BODY);return d
def read_source(root,i):
    ck(type(i)is int and i==222);base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
    f=base/PATH;ck(f.resolve(strict=True)==f);st=f.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==FULL[0])
    fd=os.open(f,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
    with os.fdopen(fd,"rb")as stream:
        cur=os.fstat(stream.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (cur.st_dev,cur.st_ino,cur.st_size)==(st.st_dev,st.st_ino,FULL[0]));v=stream.read(FULL[0]+1)
    ck(len(v)==FULL[0]);admit(i,v);return v
def stock_sql():
    rels=",".join("("+str(i)+","+ph.lit(n)+")"for i,n in enumerate(RELS))
    attrs=",".join("("+str(i)+","+ph.lit(r)+","+ph.lit(n)+")"for i,(r,n,*_)in enumerate(ATTRS))
    return sql("WITH rw(i,n) AS(VALUES "+rels+"), aw(i,rel,n) AS(VALUES "+attrs+") SELECT json_build_array("
      "'private'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),'authenticated'::regrole::oid::bigint,"
      "(SELECT json_agg(json_build_array(w.n,c.oid::bigint,c.reltype::bigint,c.relkind::text,c.relowner::bigint) ORDER BY w.i) FROM rw w JOIN pg_class c ON c.oid=to_regclass(w.n)),"
      "(SELECT json_agg(json_build_array(w.rel,w.n,a.attrelid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY w.i) FROM aw w JOIN pg_attribute a ON a.attrelid=to_regclass(w.rel) AND a.attname=w.n),"
      "(SELECT json_agg(json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) ORDER BY o.oid) FROM pg_operator o WHERE o.oid IN(98,531,2972)))::text")
@dataclass(frozen=True)
class Stock:
    namespace:int;owner:int;plpgsql:int;db:int;role:int;uid:int;rels:tuple;attrs:tuple
def parse_stock(b,u):
    x=ph.frame(b,16384);uid=ph.frame(u,128)
    ck(type(x)is list and len(x)==8 and all(m.oid(v)for v in x[:5])and x[0]>=12000 and x[2]>=12000 and x[4]>=12000 and x[4]!=x[1])
    ck(type(uid)is list and len(uid)==2 and m.oid(uid[0])and uid[0]>=12000 and type(uid[1])is int and uid[1]==2950)
    rr,aa,op=x[5:]
    ck(type(rr)is list and len(rr)==2 and all(type(r)is list and len(r)==5 and all(m.oid(r[j])for j in(1,2,4))and r[3]=="r"and r[4]==x[1]for r in rr)and tuple(r[0]for r in rr)==RELS and len({r[j]for r in rr for j in(1,2)})==4)
    rel={r[0]:r[1]for r in rr}
    ck(type(aa)is list and len(aa)==3)
    for a,(r,n,att,t,coll)in zip(aa,ATTRS):ck(ph.equal(a,[r,n,rel[r],att,t,-1,coll,False]))
    ck(ph.equal(op,[[98,67,25,25,16],[531,157,25,25,16],[2972,2956,2950,2950,16]]))
    return Stock(*x[:5],uid[0],ph.freeze(rr),ph.freeze(aa))
def cols(st):
    ck(type(st)is Stock);return {(r,n):evo.Col(att,n,t,"uuid"if t==2950 else "text",tm,co)for r,n,oid,att,t,tm,co,drop in st.attrs}
def boolean(n):
    d=raw.start_fields(n,"BOOLEXPR","boolop args location");ck(d["boolop"]=="and"and d["location"]=="@source-offset");a,b=evo.listof(d["args"]);return a,b
def op_args(n,tag,op,fn,coll):
    d=raw.start_fields(n,tag,"opno opfuncid opresulttype opretset opcollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":str(op),"opfuncid":str(fn),"opresulttype":"16","opretset":"false","opcollid":"0","inputcollid":str(coll),"location":"@source-offset"})
    a,b=evo.listof(d["args"]);return a,b
def uid(n,st):
    d=raw.start_fields(n,"FUNCEXPR","funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
    ck(d=={"funcid":str(st.uid),"funcresulttype":"2950","funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":"0","inputcollid":"0","args":"<>","location":"@source-offset"})
def policy_when(s,i,st):
    ck(type(s)is str and 0<len(s)<=16384 and type(st)is Stock);c=cols(st)
    n=p.parse_node(s)
    if active(i):u,w=boolean(n)
    else:u=n
    a,b=op_args(u,"OPEXPR",2972,2956,0)
    if active(i):uid(a,st)
    else:
        ctx=raw.Context({},{st.uid:("auth.uid",(),2950)},{})
        ck(raw.sublink(a,ctx,("product_events",),"read")== (pred.scalar(pred.call("auth.uid")),2950))
    evo.var(b,1,c[(RELS[1],"user_id")])
    if active(i):
        a,b=op_args(w,"OPEXPR",531,157,100);evo.var(a,1,c[(RELS[1],"event_name")]);lit.literal(b,"trade_completed")
    return n
def trigger_when(s,st):
    ck(type(s)is str and 0<len(s)<=8192 and type(st)is Stock);c=cols(st)[(RELS[0],"status")]
    a,b=boolean(p.parse_node(s));x,y=op_args(a,"DISTINCTEXPR",98,67,100);evo.var(x,1,c);evo.var(y,2,c)
    x,y=op_args(b,"OPEXPR",98,67,100);evo.var(x,2,c);lit.literal(y,"completed")
def rows_sql():
    return sql("WITH f AS (SELECT p.* FROM pg_proc p WHERE p.oid=to_regprocedure("+ph.lit(SIG)+")), t AS (SELECT g.* FROM pg_trigger g WHERE g.tgname="+ph.lit(NAME)+"), pol AS (SELECT p.* FROM pg_policy p WHERE p.polname="+ph.lit(PKEY)+") SELECT json_build_array("
      "(SELECT COALESCE(json_agg(json_build_array(0,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,f.proargdefaults IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)")+") ORDER BY f.oid),'[]'::json) FROM f),"
      "(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='private'::regnamespace AND p.proname="+ph.lit(NAME)+"),"
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgname::text,g.tgrelid::bigint,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgparentid::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual::text,g.tgoldtable::text,g.tgnewtable::text,pg_get_triggerdef(g.oid,false),"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.oid),'[]'::json) FROM t g),"
      "(SELECT COALESCE(json_agg(json_build_array(q.oid::bigint,q.polname::text,q.polrelid::bigint,q.polcmd::text,q.polpermissive,q.polroles::bigint[],q.polqual::text,q.polwithcheck::text,pg_get_expr(q.polqual,q.polrelid,false),pg_get_expr(q.polwithcheck,q.polrelid,false),"+ph.digest_sql("to_jsonb(q)-'polwithcheck'")+","+ph.digest_sql("to_jsonb(q)")+") ORDER BY q.oid),'[]'::json) FROM pol q))::text")
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;function:tuple|None;trigger:tuple|None;policy:tuple
def parse_rows(b,i,st):
    ck(type(st)is Stock);now=active(i);x=ph.frame(b,65536);ck(type(x)is list and len(x)==4 and type(x[1])is int and x[1]==int(now))
    f,t,pp=x[0],x[2],x[3]
    ck(type(pp)is list and len(pp)==1 and type(pp[0])is list and len(pp[0])==12);q=pp[0]
    ck(m.oid(q[0])and ph.equal(q[1:7],[PKEY,st.rels[1][1],"a",True,[st.role],None])and q[8]is None and q[9]==(NEW_EXPR if now else OLD_EXPR)and m.sha(q[10])and m.sha(q[11]))
    policy_when(q[7],i,st)
    if not now:ck(ph.equal(f,[])and ph.equal(t,[]));return Receipt(i,st,None,None,ph.freeze(q))
    ck(type(f)is list and len(f)==1 and type(f[0])is list and len(f[0])==34);r=f[0]
    ck(type(r[0])is int and r[0]==0 and m.oid(r[1])and ph.equal(r[2:29],[st.namespace,st.owner,NAME,2279,[],None,0,0,True,True,False,st.plpgsql,"v",True,False,['search_path=""'],"f","u",False,"100","0",0,0,True,True,True,True])and ph.equal(r[29:31],list(BODY))and r[31]is False and ph.acl(r[32],"f")==ACL and m.sha(r[33]))
    ck(type(t)is list and len(t)==1 and type(t[0])is list and len(t[0])==21);g=t[0]
    ck(m.oid(g[0])and len({g[0],r[1],q[0]})==3 and ph.equal(g[1:16],[NAME,st.rels[0][1],r[1],17,"O",False,0,0,0,0,False,False,0,[],""]))
    trigger_when(g[16],st);ck(g[17]is None and g[18]is None and g[19]==TR_DEF and m.sha(g[20]))
    return Receipt(i,st,ph.freeze(r),ph.freeze(g),ph.freeze(q))
def edges(r):
    ck(type(r)is Receipt and type(r.stock)is Stock);s=r.stock;now=active(r.stage);pol=(POL,r.policy[0],0);matches,events=s.rels[0][1],s.rels[1][1]
    k={pol};n=[(*pol,CL,events,0,"a"),(*pol,CL,events,2,"n"),(*pol,PROC,s.uid,0,"n")];sd=[(s.db,*pol,ROLE,s.role,"r")]
    if now:
        ck(type(r.function)is tuple and type(r.trigger)is tuple and r.trigger[3]==r.function[1])
        f=(PROC,r.function[1],0);t=(TR,r.trigger[0],0);k|={f,t}
        n += [(*pol,CL,events,5,"n"),(*t,PROC,f[1],0,"n"),(*t,CL,matches,0,"a"),(*t,CL,matches,6,"n")]
        for cl,o in ((2615,s.namespace),(2612,s.plpgsql),(1247,2279)):
            if not dep.pinned(cl,o):n.append((*f,cl,o,0,"n"))
        if not dep.pinned(ROLE,s.owner):sd.append((s.db,*f,ROLE,s.owner,"o"))
    else:ck(r.function is None and r.trigger is None)
    ck(len(k)==(3 if now else 1)and len(set(n))==len(n)and len(set(sd))==len(sd));return frozenset(k),tuple(sorted(n)),tuple(sorted(sd))
def parse_edges(b,r):
    k,n,s=edges(r);x=ph.frame(b,65536);ck(ph.equal(x,[[list(v)for v in n],[list(v)for v in s],[]]));return True
def zero_effective(i):
    out=["NOT EXISTS(SELECT 1 FROM public.product_events)","NOT EXISTS(SELECT 1 FROM public.matches)","NOT EXISTS(SELECT 1 FROM auth.users)"]
    if active(i):
        ref=ph.lit(SIG)+"::regprocedure::oid"
        for role in ("public","anon","authenticated","service_role"):
            q=ph.lit(role)+"::name";out.extend(("has_function_privilege("+q+","+ref+",'EXECUTE') IS false","has_function_privilege("+q+","+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
        for role in ("anon","authenticated","service_role"):
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false OR has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false))")
    return tuple(out)
def directory(r):
    ck(type(r)is Receipt);return frozenset((v[0],v[1])for v in edges(r)[0]if v[0]==PROC)
def bind(r,owner,private,plpgsql,db,role,uid,relations,attrs,allDir):
    ck(type(r)is Receipt and type(uid)is tuple and len(uid)==2 and m.oid(uid[0])and type(uid[1])is int and uid[1]==2950 and type(relations)is dict and type(attrs)is dict and type(allDir)is frozenset)
    s=r.stock;ck((owner,private,plpgsql,db,role,uid[0])==(s.owner,s.namespace,s.plpgsql,s.db,s.role,s.uid))
    wantrels={v[0]:(v[1],v[2],v[4],v[3])for v in s.rels};wantattrs={tuple(v[:2]):v[3:]for v in s.attrs}
    ck(set(relations)==set(wantrels)and set(attrs)==set(wantattrs)and all(ph.equal(relations[k],v)for k,v in wantrels.items())and all(ph.equal(attrs[k],v)for k,v in wantattrs.items()))
    ck(all((CL,v[1])in allDir for v in s.rels)and directory(r)<=allDir);return True
def project_policy(r,pols):
    ck(type(r)is Receipt and type(pols)is dict and KEY in pols)
    q=r.policy;got=pols[KEY]
    want=(q[0],q[2],q[3],q[4],list(q[5]),q[8],q[9],None,policy_when(q[7],r.stage,r.stock))
    ck(type(got)is tuple and len(got)==9 and got[:4]==want[:4]and ph.equal(got[4],want[4])and got[5:]==want[5:])
    return {k:v for k,v in pols.items() if k!=KEY}
def project_trigger_dir(r,d):
    ck(type(r)is Receipt and type(d)is tuple and len(d)>=1 and all(type(v)is tuple and len(v)==5 and all(m.oid(v[j])for j in(0,1,2))and type(v[3])is int and 0<=v[3]<=4294967295 and m.sha(v[4])for v in d))
    ck(tuple(sorted(d,key=lambda v:v[0]))==d and len({v[0]for v in d})==len(d))
    if not active(r.stage):return d
    t=r.trigger;want=(t[0],t[2],t[3],t[9],t[20]);ck(want in d);return tuple(v for v in d if v!=want)
def transition(i,b,a):
    ck(type(i)is int and i in STAGES[1:]and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
    if i==222:
        x,y=b.policy,a.policy;ck(x[:7]==y[:7]and x[8]is y[8] is None and x[10]==y[10]and x[7]!=y[7]and x[9]!=y[9]and x[11]!=y[11])
        ck(b.function is b.trigger is None and a.function is not None and a.trigger is not None and edges(b)[0]<edges(a)[0])
    else:ck(b.function==a.function and b.trigger==a.trigger and b.policy==a.policy and edges(b)==edges(a))
    return True
def labels(i):
    stage_ok(i);return ("stock","rows","edges","effective_empty")
def capture(s,i,emit):
    import j61_control as old
    import j63_meta as prior
    stage_ok(i);s.write(old.SCOPE)
    emit("stock");s.write(stock_sql());b=s.line(16384);s.write(p.UID_SQL);st=parse_stock(b,s.line(128))
    emit("rows");s.write(rows_sql());r=parse_rows(s.line(65536),i,st)
    emit("edges");keys,_,_=edges(r);s.write(dep.edge_sql(keys,st.db));parse_edges(s.line(65536),r)
    emit("effective_empty");old.scalar(s,prior.bool_sql(zero_effective(i)));s.write(old.RESTORE);return r
def run(*_):raise ValueError("Held until actual220 and full independently reviewed sterile controller")
