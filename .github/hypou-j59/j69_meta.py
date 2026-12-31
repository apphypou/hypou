"""J69 conditional 168–169 exact source admissions and metadata-only gates.
No 170+, no app routines called, no runtime/provider/network or production.
"""
import hashlib,re,json,stat
import j63_meta as prior
import j61_shape as shape
import j66_capture as c66
import j62_policy as p
ck=prior.ck
ORDINALS=(168,169)
STAGES=(167,)+ORDINALS
PINS={
 168:("supabase/migrations/20261005121000_approximate_coordinates.sql",1349,"2c19f1e2505cfa1077e9bf93effbe86910f1319ab98721172733b85696d9825e","e4c9647a0f5f85ba3d2b80df065cd9ba1a8c831e"),
 169:("supabase/migrations/20261005122000_match_pagination.sql",1019,"6786efe42bf55b4f5449e6c82dd1173dee443fd7385ffa17a63b27d16e00f5a3","c393809b6416678ce0239687a07ad31082aacd94"),
}
DERIVED=(1334,"88ad054b2a6e34d93e36d143887a4610182d15196578ab5cc50e3ab355774ecd")
WRAPPERS=((1,b"BEGIN;\n","b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"),(26,b"COMMIT;\n","e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"))
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    if i==169:return raw
    lines=raw.splitlines(keepends=True)
    ck(len(lines)==26 and tuple((j,l)for j,l in enumerate(lines,1)if l in(b"BEGIN;\n",b"COMMIT;\n"))==tuple((j,v)for j,v,h in WRAPPERS))
    for j,v,h in WRAPPERS:ck(lines[j-1]==v and hashlib.sha256(v).hexdigest()==h)
    d=b"".join(l for j,l in enumerate(lines,1)if j not in {v[0]for v in WRAPPERS})
    ck(d!=raw and len(d)==DERIVED[0]and hashlib.sha256(d).hexdigest()==DERIVED[1]);return d
def read_source(root,i):
    ck(type(i)is int and i in PINS);path,n,_,_=PINS[i];f=root/path
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==n)
    raw=f.read_bytes();admit(i,raw);return raw
TRIGGERS=(("profiles","minimize_profile_coordinates"),("items","minimize_item_coordinates"))
FUNS=((168,"minimize_location_coordinates","trigger","plpgsql","v","ee7647b9ef3bb931f5af6e50b5568a8fbc894e5cb885f2ad84ce814b8afbff8a",shape.FALL),
      (169,"my_match_counts","jsonb","sql","s","b9f9b62df9594c676f7885018792ac16ac9adbe5e36c889eae4a7ed349ec4b25",shape.AUTH))
INDEXES=(("matches_user_a_created_id_idx","user_a_id"),("matches_user_b_created_id_idx","user_b_id"))
ADDS={
 168:{prior.fn(FUNS[0][1],"",False),prior.fn(FUNS[0][1],"",True)}|{prior.pub("trigger",t,n)for t,n in TRIGGERS},
 169:{prior.fn(FUNS[1][1],"",False),prior.fn(FUNS[1][1],"",True)}|{prior.pub("index","matches",n)for n,_ in INDEXES}}
def catalog_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    ck(set(a)-set(b)==ADDS[i] and set(b)<=set(a)and all(a[k]==b[k]for k in b));return True
# Source stock initial schema default grant: four named roles, all rights.
# PostgreSQL17 hardwired global table no PUBLIC, function PUBLIC execute;
# source136 schema-local revoke cannot subtract hardwired global default.
# Two public-scoped rows, zero postgres global r/f, one exact row set.
DEFAULTS=(
 "NOT EXISTS(SELECT 1 FROM pg_default_acl WHERE defaclrole='postgres'::regrole AND defaclnamespace=0 AND defaclobjtype IN ('r','f'))",
 "(SELECT count(*) FROM pg_default_acl WHERE defaclrole='postgres'::regrole AND defaclnamespace='public'::regnamespace AND defaclobjtype IN ('r','f'))=2",
)
def acl_default(kind,rights):
    wanted="ARRAY["+",".join(shape.lit(role+":"+pr)for role in sorted(("postgres","anon","authenticated","service_role"))for pr in sorted(rights))+"]::text[]"
    return ("EXISTS(SELECT 1 FROM pg_default_acl d WHERE d.defaclrole='postgres'::regrole AND d.defaclnamespace='public'::regnamespace AND d.defaclobjtype="+shape.lit(kind)+" AND (SELECT array_agg(pg_get_userbyid(a.grantee)::text||':'||a.privilege_type ORDER BY (pg_get_userbyid(a.grantee)::text||':'||a.privilege_type) COLLATE \"C\") FROM aclexplode(d.defaclacl) a)="+wanted+" AND NOT EXISTS(SELECT 1 FROM aclexplode(d.defaclacl) a WHERE a.grantee=0 OR a.grantor<>'postgres'::regrole OR a.is_grantable))")
DEFAULTS=DEFAULTS+(acl_default("r",shape.ALL_PRIVS),acl_default("f",("EXECUTE",)))
SAFETY=(
 "current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.profiles)",
 "((SELECT count(*)=2 AND bool_and(relowner='postgres'::regrole AND relkind='r' AND relrowsecurity) FROM pg_class WHERE oid IN ('public.items'::regclass,'public.profiles'::regclass))) IS TRUE",
 "NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgrelid IN ('public.items'::regclass,'public.profiles'::regclass) AND tgenabled IN ('A','O') AND (tgtype::int&16)=16 AND (tgtype::int&1)=0)",
 "NOT EXISTS(SELECT 1 FROM pg_rewrite WHERE ev_class IN ('public.items'::regclass,'public.profiles'::regclass))",
)
def groups(stage):
    ck(type(stage)is int and stage in STAGES);f=[];g=[];idx=[]
    for onset,name,ret,lang,vol,body,roles in FUNS:
        sig=name+"()"
        f.append("(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname="+shape.lit(name)+")="+str(int(stage>=onset)))
        if stage<onset:f.append("to_regprocedure("+shape.lit("public."+sig)+") IS NULL");continue
        sql=c66.function_shape(sig,(),(),ret,False,lang,vol,0)
        replacements=(("p.prosecdef","NOT p.prosecdef"),("p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL"),("ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector"))
        for a,b in replacements:ck(sql.count(a)==1);sql=sql.replace(a,b)
        f.extend((sql,shape.exact_function_acl(sig,roles)))
        if onset==169:f.extend(c66.rpc_effective(sig))
    for t,n in TRIGGERS:
        if stage>=168:g.append(shape.trigger(t,n,FUNS[0][1],23,("latitude","longitude")))
        else:g.append("NOT EXISTS(SELECT 1 FROM pg_trigger t WHERE tgrelid="+shape.lit("public."+t)+"::regclass AND tgname="+shape.lit(n)+")")
    for name,col in INDEXES:
        if stage>=169:idx.extend(c66.index(name,"matches",(col,"created_at","id"),(0,3,3),("uuid","timestamptz","uuid"),("uuid_ops","timestamptz_ops","uuid_ops")))
        else:idx.append("to_regclass("+shape.lit("public."+name)+") IS NULL")
    return (("j69_coordinate_safety",SAFETY),("j69_default_acl",DEFAULTS),("j69_new_functions",tuple(f)),("j69_coordinate_triggers",tuple(g)),("j69_match_indexes",tuple(idx)))
TRIGGER_CAP=32768
TRIGGER_SQL=b"""WITH rows AS (
 SELECT t.oid::bigint o,t.tgrelid::bigint rel,t.tgname::text n,t.tgenabled::text e,t.tgfoid::bigint f,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex') digest
 FROM pg_trigger t WHERE t.tgrelid IN ('public.items'::regclass,'public.profiles'::regclass) ORDER BY t.oid
) SELECT coalesce(json_agg(json_build_array(o,rel,n,e,f,digest) ORDER BY o),'[]'::json)::text FROM rows;
"""
def parse_triggers(raw,stage,profile_oid,item_oid,func_oid):
    rows=p.frame(raw,TRIGGER_CAP);ck(type(rows)is list and 1<=len(rows)<=128)
    ck(prior.oid(profile_oid)and prior.oid(item_oid)and profile_oid!=item_oid)
    out={};last=0
    for x in rows:
        ck(type(x)is list and len(x)==6 and prior.oid(x[0])and x[0]>last and x[1]in(profile_oid,item_oid)and type(x[2])is str and len(x[2])>0 and x[3]in("O","D","R","A")and prior.oid(x[4])and prior.digest(x[5]))
        k=(x[1],x[2]);ck(k not in out);out[k]=(x[0],*x[3:]);last=x[0]
    added={(profile_oid,TRIGGERS[0][1]),(item_oid,TRIGGERS[1][1])}
    ck(set(out)&added==(added if stage>=168 else set()))
    if stage>=168:ck(prior.oid(func_oid)and all(out[k][1]=="O"and out[k][2]==func_oid for k in added))
    return out
def trigger_delta(i,b,a,profile_oid,item_oid):
    ck(type(i)is int and i in ORDINALS and set(b)<=set(a)and all(a[k]==b[k]for k in b))
    wanted={(profile_oid,TRIGGERS[0][1]),(item_oid,TRIGGERS[1][1])}if i==168 else set()
    ck(set(a)-set(b)==wanted and all(a[k][0]not in {v[0]for v in b.values()}for k in wanted));return True
TARGET_CAP=8192
def targets_sql(stage):
    ck(type(stage)is int and stage in STAGES)
    # Both names queried even before creation; strict expected set by stage.
    values=",".join("("+str(j)+","+shape.lit("public."+v[1]+"()")+")"for j,v in enumerate(FUNS))
    return ("WITH want(i,sig) AS (VALUES "+values+"), rows AS (SELECT w.i,p.oid::bigint,p.prosecdef,encode(sha256(convert_to(p.prosrc,'UTF8')),'hex') body,encode(sha256(convert_to(to_jsonb(p)::text,'UTF8')),'hex') digest FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT coalesce(json_agg(json_build_array(i,oid,prosecdef,body,digest) ORDER BY i),'[]'::json)::text FROM rows;\n").encode()
def parse_targets(raw,stage):
    rows=p.frame(raw,TARGET_CAP);wanted=[v for v in FUNS if stage>=v[0]];ck(type(rows)is list and len(rows)==len(wanted));o={}
    for i,(x,v) in enumerate(zip(rows,wanted)):
        ck(type(x)is list and len(x)==5 and type(x[0])is int and x[0]==i and prior.oid(x[1])and x[2]is False and x[3]==v[-2]and prior.digest(x[4]));o[v[1]]=tuple(x[1:])
    ck(len({x[0]for x in o.values()})==len(o));return o
def target_delta(i,b,a):
    ck(i in ORDINALS and set(a)-set(b)=={next(v[1]for v in FUNS if v[0]==i)} and set(b)<=set(a)and all(a[k]==b[k]for k in b))
    ck(all(a[k][0]not in {v[0]for v in b.values()}for k in set(a)-set(b)));return True
INDEX_CAP=4096
INDEX_SQL=("SELECT coalesce(json_agg(json_build_array(c.relname::text,c.oid::bigint,i.indrelid::bigint,encode(sha256(convert_to(jsonb_build_array(to_jsonb(i),to_jsonb(c))::text,'UTF8')),'hex')) ORDER BY c.relname COLLATE \"C\"),'[]'::json)::text FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relname IN ("+",".join(shape.lit(n)for n,_ in INDEXES)+");\n").encode()
def parse_indexes(raw,stage,match_oid):
    ck(prior.oid(match_oid));rows=p.frame(raw,INDEX_CAP);wanted=tuple(n for n,_ in INDEXES)if stage>=169 else ()
    ck(type(rows)is list and len(rows)==len(wanted));out={}
    for r,n in zip(rows,wanted):
        ck(type(r)is list and len(r)==4 and r[0]==n and prior.oid(r[1])and r[2]==match_oid and prior.digest(r[3]));out[n]=tuple(r[1:])
    ck(len({v[0]for v in out.values()})==len(out));return out
