"""Held PG17.12 exact dependency witness for J77 target objects.
No live SQL, role, provider, client or application-routine execution.
Source basis: IsPinnedObject catalog.c and transam.h; pg_proc.c,
rewriteDefine.c, policy.c, trigger.c, pg_namespace.c, heap.c,
pg_type.c, pg_attrdef.c, pg_constraint.c, index.c, toasting.c,
dependency.c, pg_shdepend.c. Quoted prosrc is not parsed dependency data.
"""
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
ck=m.ck
C={"pg_class":1259,"pg_proc":1255,"pg_namespace":2615,"pg_type":1247,"pg_language":2612,"pg_rewrite":2618,"pg_policy":3256,"pg_trigger":2620,"pg_constraint":2606,"pg_attrdef":2604,"pg_authid":1260,"pg_database":1262}
CL=C["pg_class"];PROC=C["pg_proc"];NS=C["pg_namespace"];TYPE=C["pg_type"];LANG=C["pg_language"];RULE=C["pg_rewrite"];POL=C["pg_policy"];TRIG=C["pg_trigger"];CON=C["pg_constraint"];DEF=C["pg_attrdef"];ROLE=C["pg_authid"]
ROLES=("anon","authenticated","postgres","service_role")
def pinned(cl,oid):
    ck(type(cl)is int and m.oid(oid))
    if oid>=12000:return False
    # REL_17_12 catalog.c exceptions public namespace/database/large objects.
    if cl==2613 or cl==1262 or (cl==NS and oid==2200):return False
    return True
def address(c,o,s=0):
    ck(c in C.values()and m.oid(o)and type(s)is int and 0<=s<=1600)
    return (c,o,s)
@dataclass(frozen=True)
class IDs:
    database:int
    role_ids:tuple
    languages:tuple
    private_details:tuple|None
def identity_sql(stage):
    ph.stage_ok(stage)
    private="NULL"if stage==188 else(
     "(SELECT json_build_array(t.oid::bigint,t.reltype::bigint,ty.typarray::bigint,t.reltoastrelid::bigint,i.indexrelid::bigint,i.indrelid::bigint,i.indkey::smallint[],i.indclass::oid[]::bigint[],i.indcollation::oid[]::bigint[],i.indisunique,i.indisvalid,i.indisready,i.indislive,ic.relkind::text,ic.relowner::bigint,ic.reltablespace::bigint,t.reltablespace::bigint,toas.reltablespace::bigint,pk.reltablespace::bigint,"
     "(SELECT json_agg(json_build_array(d.adnum,d.oid::bigint,d.adrelid::bigint,pg_get_expr(d.adbin,d.adrelid),d.adbin::text) ORDER BY d.adnum) FROM pg_attrdef d WHERE d.adrelid=t.oid),"
     "(SELECT json_agg(json_build_array(y.oid::bigint,y.typinput::oid::bigint,y.typoutput::oid::bigint,y.typreceive::oid::bigint,y.typsend::oid::bigint,y.typmodin::oid::bigint,y.typmodout::oid::bigint,y.typanalyze::oid::bigint,y.typsubscript::oid::bigint,y.typbasetype::bigint,y.typcollation::bigint) ORDER BY y.oid) FROM pg_type y WHERE y.oid IN (t.reltype,ty.typarray)),"
     "(SELECT count(*) FROM pg_index a WHERE a.indrelid=t.reltoastrelid)) FROM pg_class t JOIN pg_namespace n ON n.oid=t.relnamespace AND n.nspname='private' JOIN pg_type ty ON ty.oid=t.reltype JOIN pg_class toas ON toas.oid=t.reltoastrelid JOIN pg_index i ON i.indrelid=toas.oid JOIN pg_class ic ON ic.oid=i.indexrelid JOIN pg_class pk ON pk.oid=(SELECT c.conindid FROM pg_constraint c WHERE c.conrelid=t.oid AND c.contype='p') WHERE t.relname='signup_limits')")
    return ph.enc("SELECT json_build_array((SELECT oid::bigint FROM pg_database WHERE datname=current_database()),"
     "(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN ('anon','authenticated','postgres','service_role')),"
     "(SELECT json_agg(json_build_array(lanname::text,oid::bigint) ORDER BY lanname::text COLLATE \"C\") FROM pg_language WHERE lanname IN ('sql','plpgsql')),"
     "(SELECT json_agg(json_build_array(c.relname::text,c.oid::bigint) ORDER BY c.relname::text COLLATE \"C\") FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='pg_catalog' AND c.relname IN ("+",".join(ph.lit(k)for k in sorted(C))+")),"
     "current_setting('default_tablespace'),"+private+")::text")
def parse_ids(b,stage,receipt):
    ph.stage_ok(stage);ck(receipt.stage==stage);x=ph.frame(b,32768);ck(type(x)is list and len(x)==6 and m.oid(x[0]))
    roles=x[1];langs=x[2];ck(type(roles)is list and len(roles)==4 and tuple(y[0]for y in roles)==ROLES and all(type(y)is list and len(y)==2 and m.oid(y[1])for y in roles)and len({y[1]for y in roles})==4)
    ck(dict(roles)["postgres"]==receipt.identities[0]);ck(type(langs)is list and len(langs)==2 and tuple(y[0]for y in langs)==("plpgsql","sql")and all(type(y)is list and len(y)==2 and m.oid(y[1])for y in langs))
    ck(dict(langs)["sql"]==14 and dict(langs)["plpgsql"]>=12000)
    ck(ph.equal(x[3],[[k,v]for k,v in sorted(C.items())])and x[4]=="")
    p=x[5]
    if stage==188:ck(p is None and receipt.private is None)
    else:
        ck(type(p)is list and len(p)==22 and receipt.private is not None)
        # Previous exact private table physical receipt binds rowtype, array,
        # toast, table/PK index and the two raw default expressions.
        pr=receipt.private_raw;ck(type(pr)is tuple and len(pr)==11)
        t=pr[1];types=pr[7];comp=types[1];arr=types[0];toast=pr[8]
        ck(all(m.oid(v)for v in p[:6])and p[:4]==[t[0],comp[1],arr[1],t[3]]and p[5]==t[3])
        ck(len({p[0],p[3],p[4],receipt.private.index_oid})==4 and ph.equal(p[6:9],[[1,2],[1981,1978],[0,0]]))
        ck(all(p[k]is True for k in (9,10,11,12))and p[13]=="i"and p[14]==dict(roles)["postgres"]and ph.equal(p[15:19],[0,0,0,0])and (type(p[21])is int and p[21]==1))
        defs,typs=p[19:21]
        ck(type(defs)is list and len(defs)==2)
        for j,d in enumerate(defs,2):
            ck(type(d)is list and len(d)==5 and type(d[0])is int and d[0]==j and m.oid(d[1])and d[2]==t[0]and (d[3],d[4])==(pr[2][j-1][16],pr[2][j-1][17]))
            ph.private_default(pr[2][j-1][1],d[4],d[3])
        ck(defs[0][1]!=defs[1][1])
        ck(type(typs)is list and len(typs)==2 and {r[0]for r in typs}=={comp[1],arr[1]})
        # Generated type I/O/support are bootstrap-pinned; no arbitrary live
        # dependent type method is allowed. Domains/collation absent.
        for y in typs:
            ck(type(y)is list and len(y)==11 and all(type(k)is int and 0<=k<12000 for k in y[1:]))
            # heap.c AddNewRelationType / generated array TypeCreate exact support procedures; all pinned.
            comp_methods=[2290,2291,2402,2403,0,0,0,0,0,0]
            arr_methods=[750,751,2400,2401,0,0,3816,6179,0,0]
            ck(ph.equal(y[1:],comp_methods if y[0]==comp[1]else arr_methods))
    return IDs(x[0],tuple(tuple(v)for v in roles),tuple(tuple(v)for v in langs),None if p is None else ph.freeze(p))
def dep(k,ref,kind):
    ck(kind in ("n","a","i"))
    return (*k,*ref,kind)
def sh(k,ref,kind,db):
    ck(kind in ("o","a","r")and m.oid(db)and m.oid(ref))
    return (db,*k,ROLE,ref,kind)
def expected(stage,receipt,ids):
    ph.stage_ok(stage);ck(receipt.stage==stage and type(ids)is IDs)
    o=dict(zip(("owner","public","private","app_role","messages","auth_uid","blocked"),receipt.identities[:7]));roles=dict(ids.role_ids);langs=dict(ids.languages)
    keys=set();normal=set();shared=set()
    def target(c,oid):
        k=address(c,oid);ck(k not in keys);keys.add(k);return k
    def add(k,c,oid,sub=0,kind="n"):
        r=address(c,oid,sub)
        if not pinned(c,oid):normal.add(dep(k,r,kind))
    def acl(k,rights):
        if not pinned(ROLE,o["owner"]):shared.add(sh(k,o["owner"],"o",ids.database))
        for role,grantor,_,_ in rights:
            ck(grantor=="postgres")
            if role not in ("PUBLIC","postgres"):
                oid=roles[role]
                if not pinned(ROLE,oid):shared.add(sh(k,oid,"a",ids.database))
    for n,r in receipt.routines:
        schema=n.split(".",1)[0];k=target(PROC,r.oid)
        add(k,NS,o[schema]);add(k,LANG,langs[r.language])
        type_names=(r.signature.split(",")if r.signature else[])+[r.result]+[v[1]for v in r.out]
        for v in type_names:add(k,TYPE,ph.type_oid(v,o))
        # Only source text body and pinned constant defaults; prosqlbody NIL
        # checked by physical adapter. No fictional dependencies from body.
        acl(k,r.acl)
    v=receipt.view;vr=target(CL,v.oid);dr=target(CL,v.directory_oid);rule=target(RULE,v.rule_oid)
    for k,rights in((vr,v.view_acl),(dr,v.directory_acl)):
        add(k,NS,o["public"]);acl(k,rights)
    # Existing runtime_settings relation is bound by the raw view capture.
    rid=receipt.view_raw[2][1];rr=target(CL,rid);add(rr,NS,o["public"]);acl(rr,m.grants(("postgres","service_role"),m.ALL))
    add(rule,CL,v.oid,kind="i")
    for n in range(1,10):add(rule,CL,v.directory_oid,n)
    if stage>=189:
        for n in (1,2):add(rule,CL,rid,n)
        add(rule,PROC,o["auth_uid"]);add(rule,PROC,o["blocked"])
    p=receipt.policy;pk=target(POL,p.oid);add(pk,CL,p.relation_oid,kind="a")
    for n in (2,11):add(pk,CL,p.relation_oid,n)
    add(pk,PROC,o["auth_uid"])
    if stage>=189:add(pk,PROC,o["blocked"])
    if stage>=189:
        q=receipt.private;z=ids.private_details;schema=target(NS,q.schema);acl(schema,q.schema_acl)
        tbl=target(CL,q.table);add(tbl,NS,q.schema);acl(tbl,q.table_acl)
        idx=target(CL,q.index_oid);con=target(CON,q.constraint_oid)
        add(idx,CON,q.constraint_oid,kind="i");add(con,CL,q.table,1,"a")
        comp=target(TYPE,z[1]);arr=target(TYPE,z[2]);add(comp,CL,q.table,kind="i");add(arr,TYPE,z[1],kind="i")
        toast=target(CL,z[3]);ti=target(CL,z[4]);add(toast,CL,q.table,kind="i")
        for n in (1,2):add(ti,CL,z[3],n,"a")
        for d in z[19]:
            k=target(DEF,d[1]);add(k,CL,q.table,d[0],"a")
    for g in receipt.media_guards:
        k=target(TRIG,g.oid);add(k,PROC,g.function_oid);add(k,CL,g.table_oid,kind="a")
    # Role deps use exact source ACL; no policy role deps for PUBLIC=0,
    # no owner deps on triggers/rules/constraints/indexes/dependent types.
    return frozenset(keys),tuple(sorted(normal)),tuple(sorted(shared))
def edge_sql(keys,db):
    ck(type(keys)is frozenset and 1<=len(keys)<=100 and m.oid(db))
    ck(all(type(q)is tuple and len(q)==3 and q[2]==0 and q==address(*q)for q in keys))
    v=",".join("("+str(k[0])+"::oid,"+str(k[1])+"::oid)"for k in sorted(keys))
    cte="WITH want(c,o) AS (VALUES "+v+") "
    return ph.enc(cte+"SELECT json_build_array("
        "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN want w ON d.classid=w.c AND d.objid=w.o),"
        "(SELECT COALESCE(json_agg(json_build_array(d.dbid::bigint,d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.deptype::text) ORDER BY d.dbid,d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.deptype),'[]'::json) FROM pg_shdepend d JOIN want w ON d.classid=w.c AND d.objid=w.o WHERE d.dbid="+str(db)+"::oid),"
        "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN want w ON d.refclassid=w.c AND d.refobjid=w.o WHERE NOT EXISTS(SELECT 1 FROM want x WHERE x.c=d.classid AND x.o=d.objid)))::text")
@dataclass(frozen=True)
class Edges:
    stage:int
    keys:frozenset
    normal:tuple
    shared:tuple
    incoming:tuple
EDGE_TAGS=frozenset(("POLICY_BIND","EDGE_IO","FRAME","OUT_NORMAL","OUT_SHARED","IN_SHAPE","IN_KEY","IN_MULTIPLICITY","IN_ORDER"))
def fail_category(stage,category):
    import os
    if os.environ.get("HYPOU_J77_VIEW_CATEGORY")=="1" and type(stage)is int and 188<=stage<=199 and category in EDGE_TAGS:
        v=("D"+str(stage)+":"+category+"\n").encode("ascii")
        if os.write(5,v)!=len(v):raise ValueError("J77 edge category refused")
def parse_edges(b,stage,receipt,ids,twice):
    ctx=["FRAME"]
    try:return parse_edges_parts(b,stage,receipt,ids,twice,ctx)
    except Exception:
        fail_category(stage,ctx[0]);raise
def parse_edges_parts(b,stage,receipt,ids,twice,ctx):
    keys,normal,shared=expected(stage,receipt,ids);x=ph.frame(b,131072);ck(type(x)is list and len(x)==3)
    # Outgoing exact source-derived sets: no omitted, additional or duplicate
    # dependencies (including shared owner+ACL and subid).
    ctx[0]="OUT_NORMAL";ck(ph.equal(x[0],[list(v)for v in normal]))
    ctx[0]="OUT_SHARED";ck(ph.equal(x[1],[list(v)for v in shared]))
    ctx[0]="IN_SHAPE"
    incoming=x[2];ck(type(incoming)is list and len(incoming)<=2048)
    # Incoming out-of-scope edges are fully retained; no dynamic baseline
    # learning of their semantics. Legacy peer must establish predecessor.
    rows=[]
    for r in incoming:
        ctx[0]="IN_SHAPE"
        ck(type(r)is list and len(r)==7 and all(type(r[i])is int for i in range(6))and all(m.oid(r[i])for i in(0,1,3,4))and 0<=r[2]<=1600 and 0<=r[5]<=1600 and type(r[6])is str and len(r[6])==1)
        ctx[0]="IN_KEY"
        ck((r[3],r[4],0)in keys and (r[0],r[1],0)not in keys);rows.append(tuple(r))
    ctx[0]="IN_MULTIPLICITY"
    ck(type(twice)is frozenset and len(twice)==8 and len({e[1]for e in twice})==8)
    for e in twice:
        ck(type(e)is tuple and len(e)==7 and e==(POL,e[1],0,PROC,e[4],0,"n")and m.oid(e[1])and m.oid(e[4])and (PROC,e[4],0)in keys and (POL,e[1],0)not in keys)
    from collections import Counter
    counts=Counter(rows);ck(all(counts[e]==2 for e in twice)and all(n==(2 if e in twice else 1)for e,n in counts.items()))
    ctx[0]="IN_ORDER"
    # SQL orders by entire fields. Deptype ASCII matches C for these enums.
    ck(tuple(rows)==tuple(sorted(rows)))
    return Edges(stage,keys,normal,shared,tuple(rows))
def delta(i,b,a,oldid,newid):
    ck(type(i)is int and i in m.ORDINALS and type(b)is Edges and type(a)is Edges and (b.stage,a.stage)==(i-1,i))
    ck(oldid.database==newid.database and oldid.role_ids==newid.role_ids and oldid.languages==newid.languages)
    if i==189:ck(oldid.private_details is None and newid.private_details is not None)
    else:ck(oldid.private_details==newid.private_details)
    # Newly-added owned objects have no old non-target dependers. Any new
    # outgoing from a newly targeted object to old target was impossible before
    # because its exact new catalog OID had not existed.
    # Policy replaced #189 cannot have non-target dependers; full before and
    # after incoming sets must be identical.
    ck(b.incoming==a.incoming)
    return True
def run(*args):raise ValueError("HELD J77 dependencies; actual188 and independent capture binding required")
