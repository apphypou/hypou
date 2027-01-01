"""Held J79 exact #202–205 avatar trigger/policy catalog witnesses.
Metadata only. Never invokes app functions, creates objects, or admits SQL.
Full same-run predecessor, typed routine/table, immutable source, role/ACL,
complement, physical object directory and fresh readback are mandatory.
"""
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j77_profile_view_held as lit
ck=m.ck
STAGES=(201,202,203,204,205)
TR=2620;POL=3256;CL=1259;PROC=1255;ROLE=1260
RELS=("storage.objects","public.profiles")
ATTRS=(("storage.objects","bucket_id"),("storage.objects","name"),("public.profiles","avatar_url"))
NAMES=("queue_staged_avatar_cleanup","guard_avatar_publication","guard_retired_avatar_upload")
FNS=("public.queue_staged_avatar_cleanup","private.guard_avatar_publication","private.guard_retired_avatar_upload")
PKEY="Avatar deletion requires server cleanup"
REGEX="^[a-f0-9-]{36}/avatar-[a-f0-9-]{36}[.](jpg|jpeg|png|webp|heic|heif)$"
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def size(stage):stage_ok(stage);return min(stage-201,3)
def sql(s):return ph.enc(s)
def stock_sql():
    # Full qualification only; no caller-controlled interpolation.
    rels=",".join("("+str(i)+","+ph.lit(n)+")"for i,n in enumerate(RELS))
    attrs=",".join("("+str(i)+","+ph.lit(r)+","+ph.lit(n)+")"for i,(r,n)in enumerate(ATTRS))
    fns=",".join("("+str(i)+","+ph.lit(n)+")"for i,n in enumerate(FNS))
    return sql("WITH rw(i,n) AS(VALUES "+rels+"), aw(i,rel,n) AS(VALUES "+attrs+"), fw(i,n) AS(VALUES "+fns+") SELECT json_build_array("
      "(SELECT json_agg(json_build_array(w.n,c.oid::bigint,c.reltype::bigint,c.relkind::text,c.relowner::bigint) ORDER BY w.i) FROM rw w JOIN pg_class c ON c.oid=to_regclass(w.n)),"
      "(SELECT json_agg(json_build_array(w.rel,w.n,a.attrelid::bigint,a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY w.i) FROM aw w JOIN pg_attribute a ON a.attrelid=to_regclass(w.rel) AND a.attname=w.n),"
      "(SELECT COALESCE(json_agg(json_build_array(w.n,p.oid::bigint,n.nspname::text,p.proname::text,p.prorettype::bigint,p.pronargs,p.prokind::text,p.provolatile::text,p.prosecdef,p.proconfig,l.lanname::text,p.proowner::bigint) ORDER BY w.i),'[]'::json) FROM fw w JOIN pg_proc p ON p.oid=to_regprocedure(w.n||'()') JOIN pg_namespace n ON n.oid=p.pronamespace JOIN pg_language l ON l.oid=p.prolang),"
      "(SELECT json_build_array(oid::bigint,rolname::text) FROM pg_roles WHERE rolname='authenticated'),"
      "(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),'postgres'::regrole::oid::bigint,"
      "(SELECT json_agg(json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) ORDER BY o.oid) FROM pg_operator o WHERE o.oid IN(98,531,641)))::text")
@dataclass(frozen=True)
class Stock:
    rels:tuple
    attrs:tuple
    funcs:tuple
    role:int
    db:int
    owner:int
def parse_stock(b,stage):
    n=size(stage);x=ph.frame(b,8192);ck(type(x)is list and len(x)==7 and all(m.oid(v)for v in x[4:6]))
    rr,aa,ff,role,db,owner,ops=x
    ck(type(rr)is list and len(rr)==2 and tuple(r[0]for r in rr)==RELS)
    ck(all(type(r)is list and len(r)==5 and all(m.oid(r[i])for i in(1,2,4))and r[3]=="r"for r in rr))
    ck(len({r[i]for r in rr for i in(1,2)})==4);rel={r[0]:r[1]for r in rr}
    ck(type(aa)is list and len(aa)==3 and tuple(tuple(a[:2])for a in aa)==ATTRS)
    for a in aa:
        ck(type(a)is list and len(a)==8 and type(a[2])is int and a[2]==rel[a[0]]and type(a[3])is int and 1<=a[3]<=1600)
        ck(ph.equal(a[4:],[25,-1,100,False]))
    ck(len({(a[2],a[3])for a in aa})==3)
    ck(type(ff)is list and len(ff)==n)
    for f,w in zip(ff,FNS):
        ns,name=w.split(".");ck(type(f)is list and len(f)==12 and f[0]==w and m.oid(f[1])and ph.equal(f[2:],[ns,name,2279,0,"f","v",True,['search_path=""'],"plpgsql",owner]))
    ck(len({f[1]for f in ff})==n and type(role)is list and len(role)==2 and m.oid(role[0])and role[0]>=12000 and role[1]=="authenticated" and role[0]!=owner)
    ck(ph.equal(ops,[[98,67,25,25,16],[531,157,25,25,16],[641,1254,25,25,16]]))
    return Stock(ph.freeze(rr),ph.freeze(aa),tuple((f[0],f[1])for f in ff),role[0],db,owner)
def cols(st):
    return {(r,n):evo.Col(a,n,t,"text",tm,c)for r,n,oid,a,t,tm,c,d in st.attrs}
def boolean(n):
    d=raw.start_fields(n,"BOOLEXPR","boolop args location")
    ck(d["boolop"]=="and"and d["location"]=="@source-offset")
    a,b=evo.listof(d["args"]);return a,b
def comparison(n,op,fn,rti,col,want):
    d=raw.start_fields(n,"OPEXPR","opno opfuncid opresulttype opretset opcollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":str(op),"opfuncid":str(fn),"opresulttype":"16","opretset":"false","opcollid":"0","inputcollid":"100","location":"@source-offset"})
    a,b=evo.listof(d["args"]);evo.var(a,rti,col);lit.literal(b,want)
def trigger_when(s,st):
    ck(type(s)is str and 0<len(s)<=8192 and type(st)is Stock);c=cols(st)
    a,b=boolean(p.parse_node(s))
    comparison(a,98,67,2,c[ATTRS[0]],"avatars")
    comparison(b,641,1254,2,c[ATTRS[1]],REGEX)
def policy_when(s,st):
    ck(type(s)is str and 0<len(s)<=4096 and type(st)is Stock)
    comparison(p.parse_node(s),531,157,1,cols(st)[ATTRS[0]],"avatars")
def trigger_def(i):
    ck(type(i)is int and i in range(3))
    if i==0:
        return ("CREATE TRIGGER queue_staged_avatar_cleanup AFTER INSERT ON storage.objects FOR EACH ROW WHEN (((new.bucket_id = 'avatars'::text) AND (new.name ~ '"+REGEX+"'::text))) EXECUTE FUNCTION public.queue_staged_avatar_cleanup()")
    if i==1:return "CREATE TRIGGER guard_avatar_publication BEFORE INSERT OR UPDATE OF avatar_url ON public.profiles FOR EACH ROW EXECUTE FUNCTION private.guard_avatar_publication()"
    return "CREATE TRIGGER guard_retired_avatar_upload BEFORE INSERT OR UPDATE OF bucket_id, name ON storage.objects FOR EACH ROW EXECUTE FUNCTION private.guard_retired_avatar_upload()"
# Target named objects only, but collect every matching name across all relations.
# A collision on an unexpected relation makes the strict directory fail.
TARGET="WITH t AS (SELECT g.* FROM pg_trigger g WHERE g.tgname IN ("+",".join(ph.lit(n)for n in NAMES)+")), pol AS (SELECT p.* FROM pg_policy p WHERE p.polname="+ph.lit(PKEY)+"), z AS (SELECT 2620 AS c,t.oid FROM t UNION ALL SELECT 3256,pol.oid FROM pol)"
def rows_sql():
    return sql(TARGET+" SELECT json_build_array("
      "(SELECT COALESCE(json_agg(json_build_array(g.oid::bigint,g.tgname::text,g.tgrelid::bigint,g.tgfoid::bigint,g.tgtype,g.tgenabled::text,g.tgisinternal,g.tgconstrrelid::bigint,g.tgconstrindid::bigint,g.tgconstraint::bigint,g.tgparentid::bigint,g.tgdeferrable,g.tginitdeferred,g.tgnargs,g.tgattr::smallint[],encode(g.tgargs,'hex'),g.tgqual::text,g.tgoldtable::text,g.tgnewtable::text,pg_get_triggerdef(g.oid,false),"+ph.digest_sql("to_jsonb(g)")+") ORDER BY g.tgname::text COLLATE \"C\"),'[]'::json) FROM t g),"
      "(SELECT COALESCE(json_agg(json_build_array(q.oid::bigint,q.polname::text,q.polrelid::bigint,q.polcmd::text,q.polpermissive,q.polroles::bigint[],q.polqual::text,q.polwithcheck::text,pg_get_expr(q.polqual,q.polrelid,false),pg_get_expr(q.polwithcheck,q.polrelid,false),"+ph.digest_sql("to_jsonb(q)")+") ORDER BY q.oid),'[]'::json) FROM pol q),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN z ON d.classid=z.c AND d.objid=z.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN z ON d.refclassid=z.c AND d.refobjid=z.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(d.dbid::bigint,d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.deptype::text) ORDER BY d.dbid,d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.deptype),'[]'::json) FROM pg_shdepend d JOIN z ON d.classid=z.c AND d.objid=z.oid WHERE d.dbid=(SELECT oid FROM pg_database WHERE datname=current_database())))::text")
@dataclass(frozen=True)
class Receipt:
    stage:int
    stock:Stock
    triggers:tuple
    policy:tuple|None
    outgoing:tuple
    shared:tuple
def parse_rows(b,stage,st):
    n=size(stage);ck(type(st)is Stock and len(st.funcs)==n)
    x=ph.frame(b,65536);ck(type(x)is list and len(x)==5 and x[3]==[])
    tt,pp,dd,inc,sd=x
    ck(type(tt)is list and len(tt)==n and all(type(r)is list and len(r)==21 and m.oid(r[0])for r in tt))
    wantnames=tuple(sorted(NAMES[:n]));ck(tuple(r[1]for r in tt)==wantnames)
    rmap={r[0]:r[1]for r in st.rels};fmap=dict(st.funcs);ac=cols(st);expected=[]
    def dep(c,o,rc,ro,sub,kind):return [c,o,0,rc,ro,sub,kind]
    for r in tt:
        i=NAMES.index(r[1]);rel=RELS[1]if i==1 else RELS[0];oid=r[0];rid=rmap[rel];fid=fmap[FNS[i]]
        attrs=()if i==0 else((ATTRS[2],)if i==1 else ATTRS[:2]);ids=[ac[k].attnum for k in attrs]
        ck(ph.equal(r[2:16],[rid,fid,5 if i==0 else 23,"O",False,0,0,0,0,False,False,0,ids,""]))
        if i==0:trigger_when(r[16],st)
        else:ck(r[16]is None)
        ck(r[17]is None and r[18]is None and r[19]==trigger_def(i)and m.sha(r[20]))
        expected.extend((dep(TR,oid,PROC,fid,0,"n"),dep(TR,oid,CL,rid,0,"a")))
        k=ATTRS[:2]if i==0 else attrs
        expected.extend(dep(TR,oid,CL,rid,ac[v].attnum,"n")for v in k)
    ck(type(pp)is list and len(pp)==int(stage==205));pol=None;shared=[]
    if pp:
        q=pp[0];rid=rmap[RELS[0]];ck(type(q)is list and len(q)==11 and m.oid(q[0])and ph.equal(q[1:6],[PKEY,rid,"d",False,[st.role]]))
        policy_when(q[6],st)
        ck(q[7]is None and q[8]=="(bucket_id <> 'avatars'::text)"and q[9]is None and m.sha(q[10]))
        expected.extend((dep(POL,q[0],CL,rid,0,"a"),dep(POL,q[0],CL,rid,ac[ATTRS[0]].attnum,"n")))
        shared.append([st.db,POL,q[0],0,ROLE,st.role,"r"]);pol=ph.freeze(q)
    ids=[r[0]for r in tt]+([]if pol is None else[pol[0]])
    ck(len(set(ids))==len(ids))
    ck(ph.equal(dd,sorted(expected))and ph.equal(sd,shared))
    return Receipt(stage,st,ph.freeze(tt),pol,ph.freeze(dd),ph.freeze(sd))
def transition(i,b,a):
    ck(type(i)is int and i in STAGES[1:] and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i))
    x,y=b.stock,a.stock
    ck((x.rels,x.attrs,x.role,x.db,x.owner)==(y.rels,y.attrs,y.role,y.db,y.owner))
    ck(y.funcs[:len(x.funcs)]==x.funcs and len(y.funcs)==size(i))
    before={r[1]:r for r in b.triggers};after={r[1]:r for r in a.triggers}
    ck(set(after)-set(before)==({NAMES[i-202]}if i<205 else set())and all(after.get(k)==v for k,v in before.items()))
    oldids={r[0]for r in before.values()}
    ck(all(r[0]not in oldids for k,r in after.items()if k not in before))
    if i==205:ck(b.policy is None and a.policy is not None and a.policy[0]not in oldids)
    else:ck(b.policy==a.policy==None)
    oldkeys={(TR,r[0])for r in before.values()}|({(POL,b.policy[0])}if b.policy is not None else set())
    counts={201:0,202:4,203:7,204:11,205:13}
    ck(len(b.outgoing)==counts[i-1]and len(a.outgoing)==counts[i]and len(b.shared)==int(i-1==205)and len(a.shared)==int(i==205))
    ck(tuple(r for r in a.outgoing if r[:2]in oldkeys)==b.outgoing)
    ck(tuple(r for r in a.shared if r[1:3]in oldkeys)==b.shared)
    return True
def bind(r,relations,attributes,functions,role,db):
    # Caller must pass independently captured current object identity and
    # bound typed routine OIDs from full same-run predecessor/delta witness.
    ck(type(r)is Receipt and type(relations)is dict and type(attributes)is dict and type(functions)is dict)
    st=r.stock;ck(relations=={x[0]:x[1]for x in st.rels})
    ck(attributes=={(x[0],x[1]):(x[3],x[4],x[5],x[6])for x in st.attrs}and functions==dict(st.funcs))
    ck(type(role)is int and type(db)is int and role==st.role and db==st.db)
    return True
def edges(r):
    ck(type(r)is Receipt)
    keys=frozenset((TR,x[0],0)for x in r.triggers)
    if r.policy is not None:keys=keys|{(POL,r.policy[0],0)}
    ck(type(keys)is frozenset and len(keys)==len(r.triggers)+int(r.policy is not None))
    ck(type(r.outgoing)is tuple and r.outgoing==tuple(sorted(r.outgoing))and all(x[:3]in keys for x in r.outgoing))
    ck(type(r.shared)is tuple and r.shared==tuple(sorted(r.shared))and all(x[1:4]in keys for x in r.shared))
    return keys,r.outgoing,r.shared
def labels():return ("avatar_trigger_stock","avatar_trigger_policy_rows")
def capture(s,stage,emit):
    import j61_control as old
    stage_ok(stage);s.write(old.SCOPE)
    emit(labels()[0]);s.write(stock_sql());st=parse_stock(s.line(8192),stage)
    emit(labels()[1]);s.write(rows_sql());r=parse_rows(s.line(65536),stage,st)
    s.write(old.RESTORE);return r
def run(*_):raise ValueError("Held J79 source only; complete actual predecessor and independent final chain required")
