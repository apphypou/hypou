"""Held #216–220 worker-metadata and exact dispatcher omission.
The #152 scheduler/dispatcher was deliberately omitted. #220 assumes its
existing service-only ACL but CREATE OR REPLACE would instead create a new
default-ACL net/Vault dispatcher on this disposable DB. Never send #220 SQL.
No claim function, scheduler, secret view, external or provider invocation.
"""
import hashlib,os,stat
from dataclasses import dataclass
from pathlib import Path
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j77_dependency_held as dep
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j76_meta as jobs
import j62_control as j62
import j75_inherited as inc
ck=m.ck
PIN=[[218,"supabase/migrations/20261108006000_limit_background_cleanup_concurrency.sql",[1889,"2f9e602fcf9fa142e676a242d46ada9f9e24ce752652574ed1a0544cef310ca2","3aab8bcf894fe139c3bf4a18b3aa760fd6bb6bc3"],[1874,"319918c5c84f48f15086db118e2e23ec6f95b3313a37b1337552f589f4a44d06","ab53185c2df810677c9a371c790e60eea436606c"],[1684,"c9c6a0cfaf0d3359a6cd787287d782fc692ed5ab6f575d297609506cb9696c43","41ef3c06a910cb9622090cab0e648da0b8aa4e51"]],[219,"supabase/migrations/20261108007000_prevent_background_cleanup_starvation.sql",[2509,"4294bffc3345a0c48c1950e05661d6e30bb42948a37fe7270413b72d850f3631","ed944aabc5f4dde0fe64ce26c712146311f93c2d"],[2494,"6ae01f54da0c400dc0196bb82435ae950aa4e604c1b80f1b3812a6be80153447","cd7fd40ad6005badc74ee05e6c78db9172535ca0"],[2304,"60ad1f0a171b740258814f11b022a14bfb3b8c8bc27a0b1c0ecc21042bb779b9","4b242b07b5ab798d10cf323f1e972b851d05005b"]],[220,"supabase/migrations/20261108008000_skip_background_dispatch_without_capacity.sql",[1499,"4ed1e510be06b12ffa8c6530db3d956ca22c3512524e6de89b86ba6b1e037072","d4202601f0ea82e7636aeb8393c56df1e8472ab9"],None,[1328,"440cf00a57aedc5288b7dd7264dc8b1a988c5662384371ce87da4616b86bc70a","fe2ec69d506bca6f4b9a6145bd6ca29a87e6352b"]]]
STAGES=(216,217,218,219,220);ORDINALS=(218,219,220)
NAME="public.claim_background_jobs(integer)"
OLD_BODY=[930,"cd851b673420ae0d9fe09cc043a57fbac0a8830694238829763e0d2e3587aaac"]
ACL=m.grants(("postgres","service_role"),("EXECUTE",))
ABSENT=j62.ABSENCE
def stage_ok(s):ck(type(s)is int and s in STAGES)
def pin(i):ck(type(i)is int and i in ORDINALS);return PIN[i-218]
def hashes(v):return [len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest()]
def admit(i,v):
    q=pin(i);ck(type(v)is bytes and hashes(v)==q[2] and v.startswith(b"BEGIN;\n")and v.endswith(b"COMMIT;\n"))
    b=v.split(b"$$");ck(len(b)==3 and hashes(b[1])==q[4])
    if i==220:
        # Return no executable derivative. Hash match and exact source markers
        # establish the original is the known dormant network dispatcher with
        # no privilege restoration, not a different omitted statement.
        ck(q[3]is None and b"CREATE OR REPLACE FUNCTION public.dispatch_background_jobs()" in b[0]and b"vault.decrypted_secrets" in b[1]and b"net.http_post(" in b[1]and b"REVOKE"not in b[0]+b[2]and b"GRANT"not in b[0]+b[2])
        return None
    d=v[7:-8];ck(hashes(d)==q[3]and b"CREATE OR REPLACE FUNCTION public.claim_background_jobs(p_limit integer DEFAULT 3)"in d)
    return d
def read_source(root,i):
    q=pin(i);base=Path(root);ck(base.is_absolute()and base.resolve(strict=True)==base)
    path=base/q[1];ck(path.resolve(strict=True)==path)
    st=path.lstat();ck(stat.S_ISREG(st.st_mode)and st.st_nlink==1 and st.st_size==q[2][0])
    fd=os.open(path,os.O_RDONLY|os.O_NOFOLLOW|os.O_CLOEXEC|os.O_NONBLOCK)
    with os.fdopen(fd,"rb")as f:
        cur=os.fstat(f.fileno());ck(stat.S_ISREG(cur.st_mode)and cur.st_nlink==1 and (st.st_dev,st.st_ino,st.st_size)==(cur.st_dev,cur.st_ino,cur.st_size));v=f.read(st.st_size+1)
    ck(len(v)==q[2][0]and hashes(v)==q[2]);return v
def sql(s):return ph.enc(s)
def stock_sql():
    return sql("SELECT json_build_array('public'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()),(SELECT json_build_array(c.oid::bigint,c.reltype::bigint,c.relowner::bigint,c.relnamespace::bigint,c.relkind::text,c.relrowsecurity,c.relforcerowsecurity,p.typtype::text,p.typrelid::bigint,"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(p)")+") FROM pg_class c JOIN pg_type p ON p.oid=c.reltype WHERE c.oid='public.background_jobs'::regclass),"
       "(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN('anon','authenticated','postgres','service_role')))::text")
@dataclass(frozen=True)
class Stock:
    public:int;owner:int;plpgsql:int;db:int;table:int;typ:int;tablehash:str;typehash:str;roles:tuple
def parse_stock(b):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==6 and all(m.oid(v)for v in x[:4])and x[0]==2200 and x[2]>=12000)
    q=x[4];ck(type(q)is list and len(q)==11 and all(m.oid(v)for v in q[:2])and q[0]!=q[1]and ph.equal(q[2:9],[x[1],x[0],"r",True,False,"c",q[0]])and m.sha(q[9])and m.sha(q[10]))
    r=x[5];ck(type(r)is list and len(r)==4 and tuple(v[0]for v in r)==("anon","authenticated","postgres","service_role")and all(type(v)is list and len(v)==2 and m.oid(v[1])for v in r)and len({v[1]for v in r})==4 and dict(r)["postgres"]==x[1])
    return Stock(*x[:4],q[0],q[1],q[9],q[10],ph.freeze(r))
def fn_sql():
    return sql("SELECT json_build_array((SELECT json_build_array(f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proisstrict,f.proconfig,f.prokind::text,f.proparallel::text,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proargdefaults::text,pg_get_expr(f.proargdefaults,0,true),f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'prosrc'")+") FROM pg_proc f WHERE f.oid=to_regprocedure('public.claim_background_jobs(integer)')),"
       "(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='claim_background_jobs'),(SELECT count(*) FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.proname='dispatch_background_jobs'))::text")
def default3(s,text):
    ck(text=="3"and type(s)is str and 0<len(s)<=4096)
    n=p.parse_node("{DEFAULTLIST :args "+s+"}");ck(p.fieldset(n)=={"args"});a,=evo.listof(p.field(n,"args"))
    ck(type(a)is p.Node and a.tag=="CONST"and p.fieldset(a)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    fields={k:p.field(a,k)for k in p.fieldset(a)-{"constvalue"}}
    ck(fields=={"consttype":"23","consttypmod":"-1","constcollid":"0","constlen":"4","constbyval":"true","constisnull":"false","location":"@source-offset"})
    cv=tuple(v for k,v in a.fields if k==":constvalue");ck(len(cv)==1 and len(cv[0])==2 and cv[0][0]=="4"and type(cv[0][1])is p.Group and cv[0][1].bracket=="["and cv[0][1].values==("3","0","0","0","0","0","0","0"))
def parse_fn(b,stage,st):
    stage_ok(stage);ck(type(st)is Stock);x=ph.frame(b,32768);ck(type(x)is list and len(x)==3 and ph.equal(x[1:],[1,0]));r=x[0]
    body=OLD_BODY if stage<=217 else pin(218 if stage==218 else 219)[4][:2]
    ck(type(r)is list and len(r)==34 and m.oid(r[0])and ph.equal(r[1:27],[st.public,st.owner,"claim_background_jobs",st.typ,[23],["p_limit"],1,1,True,True,True,st.plpgsql,"v",True,False,["search_path=public"],"f","u",False,"100","1000",0,0,True,True,True])and ph.equal(r[27:29],body))
    default3(r[29],r[30]);ck(r[31]is False and ph.acl(r[32],"f")==ACL and m.sha(r[33]))
    return ph.freeze(r)
def effective():
    oid=ph.lit(NAME)+"::regprocedure::oid";out=[]
    for role in("public","anon","authenticated","service_role"):
        q=ph.lit(role)+"::name,"+oid+","
        out.extend(("has_function_privilege("+q+"'EXECUTE') IS "+str(role=="service_role").lower(),"has_function_privilege("+q+"'EXECUTE WITH GRANT OPTION') IS false"))
    for role in("anon","authenticated"):
        out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+oid+",'EXECUTE') IS DISTINCT FROM false OR has_function_privilege(r.oid,"+oid+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false))")
    return tuple(out)
def expected_deps(st,fn):
    ck(type(st)is Stock and type(fn)is tuple);a=(1255,fn[0],0)
    n=tuple(sorted(((*a,2615,st.public,0,"n"),(*a,2612,st.plpgsql,0,"n"),(*a,1247,st.typ,0,"n"))))
    s=[];roles=dict(st.roles)
    if not dep.pinned(1260,st.owner):s.append((st.db,*a,1260,st.owner,"o"))
    if not dep.pinned(1260,roles["service_role"]):s.append((st.db,*a,1260,roles["service_role"],"a"))
    return frozenset({a}),n,tuple(sorted(s))
def parse_deps(b,st,fn):
    k,n,s=expected_deps(st,fn);x=ph.frame(b,32768);ck(type(x)is list and len(x)==3 and ph.equal(x[0],[list(v)for v in n])and ph.equal(x[1],[list(v)for v in s])and x[2]==[])
    return k,n,s
VAULT_STATUS=b"SELECT CASE WHEN to_regclass('vault.secrets') is null then 'ABSENT' else 'PRESENT' end;\n"
VAULT_EMPTY=b"SELECT NOT EXISTS(SELECT 1 FROM vault.secrets);\n"
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;jobs:tuple;fn:tuple;deps:tuple;vault_status:bytes
def labels():return ("absence","sterile_workers","vault","stock","jobs_shape","jobs_raw","claim","dependency","effective")
def capture(s,stage,readonly,emit):
    import j61_control as old
    import j63_meta as prior
    stage_ok(stage);ck(type(readonly)is bool);s.write(old.SCOPE)
    emit("absence");old.scalar(s,ABSENT)
    emit("sterile_workers");inc.sterile187(s,readonly)
    emit("vault");s.write(VAULT_STATUS);v=s.line(8);ck(v in (b"ABSENT\n",b"PRESENT\n"))
    if v==b"PRESENT\n":old.scalar(s,VAULT_EMPTY)
    emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
    emit("jobs_shape");old.scalar(s,prior.bool_sql(jobs.jobs_gate(188)))
    emit("jobs_raw");s.write(jobs.m72.JOBS_SQL);j=jobs.parse_jobs(s.line(jobs.m72.JOBS_CAP),188);ck(j[1]==st.table and j[2]==st.public)
    emit("claim");s.write(fn_sql());f=parse_fn(s.line(32768),stage,st)
    emit("dependency");k,_,_=expected_deps(st,f);s.write(dep.edge_sql(k,st.db));d=parse_deps(s.line(32768),st,f)
    emit("effective");old.scalar(s,prior.bool_sql(effective()));s.write(old.RESTORE)
    return Receipt(stage,st,j,f,d,v)
def transition(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and (b.stock,b.jobs,b.deps,b.vault_status)==(a.stock,a.jobs,a.deps,a.vault_status))
    if i==220:ck(b.fn==a.fn)
    else:ck(b.fn[:27]==a.fn[:27]and b.fn[27:29]!=a.fn[27:29]and b.fn[29:]==a.fn[29:])
    return True
def logical_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict and set(a)==set(b))
    want={("function","public","claim_background_jobs","integer")}if i in (218,219)else set()
    ck({k for k in b if b[k]!=a[k]}==want);return True
def omission220(root,read,connect,probe,closure,prior_receipt,prior_closure,pkg,emit):
    """Two independently opened READ ONLY sessions. No BEGIN write, no
    executable payload, no source marker, no commit, no retry. Caller
    provides full predecessor closure (all prior scopes), not a digest-only
    learned stand-alone baseline; closure itself must be read-only."""
    import j61_control as old
    ck(type(prior_receipt)is Receipt and prior_receipt.stage==219)
    emit("source_admission");v=read(root,220);ck(admit(220,v)is None);del v
    emit("package_pre");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        b=capture(s,219,True,lambda k:emit("pre:"+k));bc=closure(s,219,True)
        emit("pre_equal");ck(b==prior_receipt and bc==prior_closure)
        s.write(b"ROLLBACK;\n");s.finish()
    emit("omission_no_sql")
    emit("package_post");ck(probe()==pkg)
    with connect()as s:
        old.scalar(s,b"SELECT true;\n");s.write(old.READONLY)
        a=capture(s,220,True,lambda k:emit("fresh:"+k));ac=closure(s,220,True)
        emit("fresh_equal");ck(transition(220,b,a) and ac==bc)
        s.write(b"ROLLBACK;\n");s.finish()
    emit("done");return a,ac
def run(*_):raise ValueError("HELD: actual216 and full predecessor closure; no SQL")
