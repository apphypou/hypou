"""Held J69 #170 exact ACL/metadata receipt model; source-only.
Requires verified167–169 and independently source-pinned stock default ACL.
No SQL execution, permissions mutation, function invocation or production.
"""
import json,re
import j63_meta as prior
import j61_shape as shape
ck=prior.ck
RIGHTS=shape.ALL_PRIVS
CLIENTS=("PUBLIC","anon","authenticated")
OWNERS=("postgres","service_role")
ROLE_ORDER=("postgres","anon","authenticated","service_role")
INSERT_COLS=frozenset(("conversation_id","sender_id","content","message_type","media_url"))
WAIT_OLD="d5b22a0023dce5c04022109de59f3fc9d9ce7e2e6d8fe42d51d1483c2f396e2a"
WAIT_NEW="8c22dfb08e9b37a63afe3425a6383cad4e6d0495e3dd50309cbbdfb27f11384f"
GUARD_OLD="2db9cbf4bcbf9263058cba50498194145636f6c82f90195b82be7d3861964b4d"
GUARD_NEW="f7e540116335c104f0347e8f046475cc3386c31942da238dddfae555cee6edcd"
UPTIME="fd8778aaa08bf3913b149d4d1fbb12364a4790aa4ed5298662d2abdbac548fb2"
FUNS=("enforce_messages_update_guard()","join_waitlist(text,text)","record_database_uptime_check()")
# Source #136 exactly revokes table INSERT from auth, adds five exact
# column grants, later #170 exactly revokes UPDATE named grantees.
# Stock public schema ACL directory previously verified all8 table rights
# to four roles; same-run actual effective merged global/schema directory
# remains mandatory before any use of this conditional model.
def grant(role,priv):return (role,"postgres",priv,False)
def table_rights(stage):
    ck(type(stage)is int and stage in (169,170))
    return frozenset(grant(role,p)for role in ROLE_ORDER for p in RIGHTS
        if not(role=="authenticated"and p=="INSERT")and not(stage==170 and role in CLIENTS and p=="UPDATE"))
def col_rights(name,stage):
    ck(type(name)is str and type(stage)is int and stage in (169,170))
    return frozenset((grant("authenticated","INSERT"),))if name in INSERT_COLS else (frozenset((grant("authenticated","UPDATE"),))if name=="read_at"and stage==170 else frozenset())
def routine_rights(sig,stage):
    ck(sig in FUNS and type(stage)is int and stage in (169,170))
    # Guard CREATE OR REPLACE never changed ACL after initial creation;
    # stock creator defaults plus hard-wired PUBLIC execute yield FALL.
    if sig==FUNS[0]:return frozenset(grant(role,"EXECUTE")for role in ("PUBLIC",)+ROLE_ORDER)
    roles=ROLE_ORDER if sig==FUNS[1]else (("PUBLIC",)+ROLE_ORDER if stage==169 else OWNERS)
    return frozenset(grant(role,"EXECUTE")for role in roles)
def acl(values):
    ck(type(values)is list and len(values)<=64);out=[]
    for x in values:
        ck(type(x)is list and len(x)==4 and x[0]in ("PUBLIC",)+ROLE_ORDER and x[1]=="postgres"and x[2]in RIGHTS+("EXECUTE",)and type(x[3])is bool and x[3]is False)
        out.append(tuple(x))
    ck(len(set(out))==len(out));return frozenset(out)
def acl_expr(ref):
    return ("coalesce((SELECT json_agg(json_build_array(CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END,pg_get_userbyid(a.grantor)::text,a.privilege_type,a.is_grantable) "
      "ORDER BY a.grantee,a.grantor,a.privilege_type,a.is_grantable) FROM aclexplode("+ref+") a),'[]'::json)")
def digest_expr(ref,exclude):
    return "encode(sha256(convert_to((to_jsonb("+ref+")"+"".join("-"+shape.lit(k)for k in exclude)+")::text,'UTF8')),'hex')"
SCOPE_SQL=("WITH m AS (SELECT c.* FROM pg_class c WHERE c.oid='public.messages'::regclass), "
 "want(i,sig) AS (VALUES "+",".join("("+str(i)+","+shape.lit("public."+n)+")"for i,n in enumerate(FUNS))+"), "
 "fn AS (SELECT w.i,p.* FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
 "SELECT json_build_array(m.oid::bigint,m.relowner::bigint,m.relacl IS NULL,"+digest_expr("m",("relacl",))+","+acl_expr("m.relacl")+","
 "(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.attisdropped,a.attacl IS NULL,"+digest_expr("a",("attacl",))+","+acl_expr("a.attacl")+") ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=m.oid AND a.attnum>0),"
 "(SELECT json_agg(json_build_array(p.i,p.oid::bigint,p.proowner::bigint,p.prorettype::bigint,p.proacl IS NULL,encode(sha256(convert_to(p.prosrc,'UTF8')),'hex'),"+digest_expr("p",("i","oid","prosrc","prorettype","proacl","proargdefaults"))+",pg_get_expr(p.proargdefaults,0,true),"+acl_expr("p.proacl")+") ORDER BY p.i) FROM fn p),"
 "'public.waitlist'::regtype::oid::bigint,"
 "(SELECT count(*) FROM pg_depend d WHERE d.refclassid='pg_proc'::regclass AND d.refobjid='public.join_waitlist(text,text)'::regprocedure))::text FROM m;\n").encode()
CAP=65536
def parse(raw,stage,owner_oid):
    ck(type(stage)is int and stage in (169,170)and prior.oid(owner_oid))
    ck(type(raw)is bytes and 1<len(raw)<CAP and raw.endswith(b"\n")and raw.count(b"\n")==1)
    x=json.loads(raw);ck(type(x)is list and len(x)==9 and prior.oid(x[0])and x[1]==owner_oid and x[2]is False and prior.digest(x[3])and acl(x[4])==table_rights(stage))
    ck(type(x[5])is list and 1<=len(x[5])<=128);cols={}
    for i,row in enumerate(x[5],1):
        ck(type(row)is list and len(row)==6 and type(row[0])is int and row[0]==i and type(row[1])is str and len(row[1])>0 and row[2]is False and type(row[3])is bool and prior.digest(row[4]))
        expected=col_rights(row[1],stage);ck(acl(row[5])==expected and row[3]is(not expected)and row[1]not in cols)
        cols[row[1]]=(i,row[4],expected)
    ck(INSERT_COLS|{"read_at"}<=set(cols))
    ck(type(x[6])is list and len(x[6])==3 and prior.oid(x[7])and type(x[8])is int and x[8]==0)
    out={}
    for i,(row,sig)in enumerate(zip(x[6],FUNS)):
        ck(type(row)is list and len(row)==9 and type(row[0])is int and row[0]==i and prior.oid(row[1])and row[2]==owner_oid and type(row[4])is bool and prior.digest(row[5])and prior.digest(row[6]))
        expected_ret=(2279,(x[7]if stage==169 else 3802),2278)[i]
        expected_body=((GUARD_OLD if stage==169 else GUARD_NEW),(WAIT_OLD if stage==169 else WAIT_NEW),UPTIME)[i]
        ck(row[3]==expected_ret and row[5]==expected_body and row[7]==("NULL::text"if i==1 else None))
        rights=acl(row[8]);wanted=routine_rights(sig,stage)
        ck(row[4]is False and rights==wanted)
        out[sig]=(row[1],row[2],row[3],row[4],row[5],row[6],row[7],rights)
    ck(len({v[0]for v in out.values()})==3)
    return (x[0],owner_oid,x[3],table_rights(stage),cols,out,x[7],x[8])
def transition(b,a):
    ck(type(b)is tuple and type(a)is tuple and len(b)==len(a)==8 and b[:3]==a[:3] and b[6:]==a[6:])
    ck(b[3]==table_rights(169)and a[3]==table_rights(170) and b[3]-a[3]=={grant(role,"UPDATE")for role in ("anon","authenticated")}and a[3]<=b[3])
    bc,ac=b[4],a[4];ck(set(bc)==set(ac)and INSERT_COLS|{"read_at"}<=set(bc))
    for k,v in bc.items():
        w=ac[k];ck(v[:2]==w[:2] and v[2]==col_rights(k,169)and w[2]==col_rights(k,170))
    bf,af=b[5],a[5];ck(set(bf)==set(af)==set(FUNS))
    x,y=bf[FUNS[0]],af[FUNS[0]]
    ck(x[:4]==y[:4]and (x[4],y[4])==(GUARD_OLD,GUARD_NEW)and x[5:]==y[5:])
    x,y=bf[FUNS[1]],af[FUNS[1]]
    ck(x[0]!=y[0]and y[0]not in {v[0]for v in bf.values()} and x[1]==y[1]and x[2]==b[6]and y[2]==3802 and x[3]==y[3]==False and (x[4],y[4])==(WAIT_OLD,WAIT_NEW)and x[5:]==y[5:])
    x,y=bf[FUNS[2]],af[FUNS[2]]
    ck(x[:7]==y[:7]and x[4]==UPTIME and x[7]==routine_rights(FUNS[2],169)and y[7]==routine_rights(FUNS[2],170))
    return True
def effective_post():
    obj="'public.messages'::regclass::oid"
    return (
      "NOT EXISTS(SELECT 1 FROM (VALUES ('public'::name),('anon'::name),('authenticated'::name)) c(r) CROSS JOIN (VALUES ('UPDATE'::text),('UPDATE WITH GRANT OPTION'::text)) p(v) WHERE has_table_privilege(c.r,"+obj+",p.v) IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN (VALUES ('UPDATE'::text),('UPDATE WITH GRANT OPTION'::text)) p(v) WHERE c.rolname IN ('anon','authenticated') AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_table_privilege(r.oid,"+obj+",p.v) IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_attribute a CROSS JOIN (VALUES ('public'::name),('anon'::name),('authenticated'::name)) c(r) WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege(c.r,"+obj+",a.attnum,'UPDATE') IS DISTINCT FROM (c.r='authenticated' AND a.attname='read_at') OR has_column_privilege(c.r,"+obj+",a.attnum,'UPDATE WITH GRANT OPTION') IS DISTINCT FROM false))",
      "NOT EXISTS(SELECT 1 FROM pg_attribute a CROSS JOIN pg_roles c CROSS JOIN pg_roles r WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND c.rolname IN ('anon','authenticated') AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND ((has_column_privilege(r.oid,"+obj+",a.attnum,'UPDATE') IS DISTINCT FROM false AND NOT(c.rolname='authenticated' AND r.rolname='authenticated' AND a.attname='read_at')) OR has_column_privilege(r.oid,"+obj+",a.attnum,'UPDATE WITH GRANT OPTION') IS DISTINCT FROM false))",
      "NOT EXISTS(SELECT 1 FROM pg_attribute a WHERE a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND (has_column_privilege('authenticated'::name,"+obj+",a.attnum,'INSERT') IS DISTINCT FROM (a.attname IN ("+",".join(shape.lit(n)for n in sorted(INSERT_COLS))+")) OR has_column_privilege('authenticated'::name,"+obj+",a.attnum,'INSERT WITH GRANT OPTION') IS DISTINCT FROM false))",
      "has_table_privilege('postgres'::name,"+obj+",'UPDATE') IS TRUE AND has_table_privilege('service_role'::name,"+obj+",'UPDATE') IS TRUE AND has_table_privilege('service_role'::name,"+obj+",'UPDATE WITH GRANT OPTION') IS FALSE",
    )

# Source-pinned stock public namespace grants plus PG17 built-in defaults.
# Exact global-row absence, not an acceptance union. This remains a
# same-run pre/post metadata guard; never create or rewrite default ACL.
DEFAULT_CAP=8192
DEFAULT_SQL=("SELECT coalesce(json_agg(json_build_array(CASE WHEN d.defaclnamespace=0 THEN 'global' ELSE 'public' END,d.defaclobjtype::text,d.defaclrole::bigint,"+acl_expr("d.defaclacl")+","+digest_expr("d",())+") ORDER BY d.defaclnamespace,d.defaclobjtype),'[]'::json)::text FROM pg_default_acl d WHERE defaclrole='postgres'::regrole AND defaclnamespace IN (0,'public'::regnamespace) AND defaclobjtype IN ('r','f');\n").encode()
def parse_defaults(raw,owner_oid):
    ck(type(raw)is bytes and 1<len(raw)<DEFAULT_CAP and raw.endswith(b"\n")and raw.count(b"\n")==1 and prior.oid(owner_oid))
    x=json.loads(raw);ck(type(x)is list and len(x)==2)
    out={}
    for row,typ in zip(x,("f","r")):
        ck(type(row)is list and len(row)==5 and row[0]=="public"and row[1]==typ and row[2]==owner_oid and prior.digest(row[4]))
        wanted=frozenset(grant(role,p)for role in ROLE_ORDER for p in (("EXECUTE",)if typ=="f"else RIGHTS))
        ck(acl(row[3])==wanted);out[typ]=(owner_oid,wanted,row[4])
    return out
def effective_routine_post():
    old_sig="'public.notify_push(uuid,text,text,jsonb)'"
    before=prior.effective("notify_push(uuid,text,text,jsonb)",True);ck(before.count(old_sig)==4)
    fn="'public.join_waitlist(text,text)'::regprocedure::oid"
    return (
      before.replace(old_sig,"'public.record_database_uptime_check()'"),
      "has_function_privilege('public'::name,"+fn+",'EXECUTE') IS FALSE AND has_function_privilege('public'::name,"+fn+",'EXECUTE WITH GRANT OPTION') IS FALSE",
      "NOT EXISTS(SELECT 1 FROM (VALUES ('anon'::name),('authenticated'::name),('service_role'::name)) c(r) WHERE has_function_privilege(c.r,"+fn+",'EXECUTE') IS DISTINCT FROM true OR has_function_privilege(c.r,"+fn+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname IN ('anon','authenticated') AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_function_privilege(r.oid,"+fn+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false)",
    )
