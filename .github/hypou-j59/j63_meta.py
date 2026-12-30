"""J63 #154 derivative / #155 exact schema metadata verifier.
Metadata-only helpers. Admission assembles only exact digest-bound permitted bytes;
controller may send only the approved derivative and exact #155 after isolation gates.
"""
import hashlib,re
from dataclasses import dataclass
import j61_shape as shape

D=lambda x:hashlib.sha256(x).hexdigest()
PINS={
154:("supabase/migrations/20260927125400_push_outbox.sql",2083,
 "b9efa16b918e9a80b8c1860d598b70e5436b33b92b7e32ba01680b9b27ee7f71","b2b2ca8f25013a86b3f02800afc2c0be43906c64"),
155:("supabase/migrations/20260927130000_queue_account_deletion.sql",1205,
 "02d74068398a5fd683e998c5308dfeca0510760240e3312bca212f9b0e7b867d","1251743a4131fef2c6b3fb26effd5921b0e5fab1"),
}
OMIT154=((17,19,34,"c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb"),
         (27,50,661,"c75422dca3ba5460e4515ca05d7ab7e41f38ecf2f06c97c303883609fbb6f243"))
DERIVATIVE154=(1388,"98fcfd2ff3c7fca2db569e380c08d2bfe42957c41ad65e3d5c43dd475cbdc958")
# Pre is previous verified #112 *inert derivative*, not the production original.
BODY112="77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87"
BODY154="fa2a4ace3a14b032378090df868a63359cba2eaea402b12e3c10143edace0d8f"
BODY155="04cfbbf200baa6287cd6f181034bd67921e9fc0185abbd081609cee6659d6528"
PROTECTED_FN=("notify_push(uuid,text,text,jsonb)","claim_background_jobs(integer)",
              "finish_background_job(uuid,uuid,boolean,text)","process_wishlist_batch(uuid,timestamptz,uuid)")
ENQUEUE="enqueue_account_deletion(uuid)"
TABLES=("background_jobs","push_delivery_receipts")
PRIVS=("DELETE","INSERT","MAINTAIN","REFERENCES","SELECT","TRIGGER","TRUNCATE","UPDATE")
COLUMN_PRIVS=("SELECT","INSERT","UPDATE","REFERENCES")
GRANTEE=("postgres","service_role")
CLIENTS=("public","anon","authenticated")
def ck(v):
    if v is not True:raise ValueError("J63 held metadata or source mismatch")
def digest(s):return type(s) is str and re.fullmatch("[0-9a-f]{64}",s) is not None
def body(raw):
    ck(type(raw) is bytes and raw.count(b"$$")==2)
    return raw.split(b"$$")[1]
def verify_original(i,raw):
    ck(type(i) is int and i in PINS and type(raw) is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n") and D(raw)==h)
    ck(hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    return True
def admit154(raw):
    """Only permitted anchored derivative; no API exposes original154 to a stream."""
    ck(verify_original(154,raw))
    lines=raw.splitlines(keepends=True)
    omit=set()
    for first,last,n,h in OMIT154:
        ck(1<=first<=last<=len(lines) and not (omit&set(range(first,last+1))))
        value=b"".join(lines[first-1:last])
        ck(len(value)==n and D(value)==h)
        omit.update(range(first,last+1))
    retained=b"".join(line for num,line in enumerate(lines,1)if num not in omit)
    ck((len(retained),D(retained))==DERIVATIVE154)
    b=body(retained)
    ck(len(b)==353 and D(b)==BODY154)
    # Exact preserved local non-call enqueue; falling through a void routine
    # is a no-op for calls. The source comment is retained as historical text,
    # not a claim of call delivery. No Vault/network/cron reference remains.
    ck(b"if coalesce(p_data->>'type','') <> 'call' then" in b and b"insert into public.background_jobs" in b and b"return;" in b)
    ck(not any(token in b.lower()for token in (b"vault.",b"net.",b"http_post",b"decrypted_secret",b"cron.",b"/functions/v1/",b"authorization",b"_url",b"_key text",b"push_hook_secret")))
    return retained
def admit155(raw):
    ck(verify_original(155,raw))
    ck(len(body(raw))==653 and D(body(raw))==BODY155)
    return raw
def pub(kind,t,x=""):return (kind,"public",t,x)
def fn(name,args,acl=False):return pub("function_acl" if acl else "function",name,args)
NEW154={pub("relation","push_delivery_receipts"),pub("policy","push_delivery_receipts","Service manages push receipts"),
 pub("column","push_delivery_receipts","job_id"),pub("column","push_delivery_receipts","token_hash"),
 pub("column","push_delivery_receipts","delivered_at"),
 pub("constraint","push_delivery_receipts","push_delivery_receipts_pkey"),
 pub("constraint","push_delivery_receipts","push_delivery_receipts_job_id_fkey"),
 pub("index","push_delivery_receipts","push_delivery_receipts_pkey")}
CHANGE154={pub("constraint","background_jobs","background_jobs_kind_check"),fn("notify_push","uuid,text,text,jsonb")}
NEW155={fn("enqueue_account_deletion","uuid"),fn("enqueue_account_deletion","uuid",True)}
CHANGE155={pub("constraint","background_jobs","background_jobs_kind_check")}
def check_delta(i,before,after):
    ck(type(i) is int and i in (154,155) and type(before) is dict and type(after) is dict)
    ck(all(type(k) is tuple and len(k)==4 and all(type(s)is str for s in k) and digest(v)
        for snap in (before,after)for k,v in snap.items()))
    add,change=(NEW154,CHANGE154)if i==154 else(NEW155,CHANGE155)
    b,a=set(before),set(after)
    ck((a-b,b-a,{k for k in a&b if after[k]!=before[k]})==(add,set(),change))
    return True

# All SQL below is fixed metadata-only predicates or zero-row reads, never a
# call to public routines, never SET ROLE, DML, worker/scheduler/provider setup.
# Role-name 'public' is PostgreSQL's pseudo-role special case (lowercase).
def literal(x):return shape.lit(x)
def regfun(sig):
    ck(sig in (*PROTECTED_FN,ENQUEUE))
    return literal("public."+sig)+"::pg_catalog.regprocedure::oid"
def regtable(name):
    ck(name in TABLES)
    return literal("public."+name)+"::pg_catalog.regclass::oid"
def plist(values):
    return "(VALUES "+",".join("("+literal(x)+"::text)"for x in values)+")"
def rlist(values):
    return "(VALUES "+",".join("("+literal(x)+"::name)"for x in values)+")"
def both(privs):
    return tuple(p for x in privs for p in (x,x+" WITH GRANT OPTION"))
def effective(name,is_func,columns=False):
    ck(type(is_func) is bool and type(columns) is bool and not (is_func and columns))
    obj=regfun(name) if is_func else regtable(name)
    privs=("EXECUTE",)if is_func else COLUMN_PRIVS if columns else PRIVS
    cf="pg_catalog.has_"+("function" if is_func else "column" if columns else "table")+"_privilege"
    arg=lambda who,priv:cf+"("+who+","+obj+(",a.attnum" if columns else "")+","+priv+")"
    attr=" CROSS JOIN pg_catalog.pg_attribute a"if columns else ""
    where=("a.attrelid="+obj+" AND a.attnum>0 AND NOT a.attisdropped AND ")if columns else ""
    # Direct effective rights, including pseudo PUBLIC and inherited ACLs:
    direct=("NOT EXISTS(SELECT 1 FROM "+rlist(CLIENTS)+" c(role) CROSS JOIN "+plist(both(privs))+
        " q(priv)"+attr+" WHERE "+where+arg("c.role","q.priv")+" IS DISTINCT FROM false)")
    # Check SET-role paths without assuming INHERIT or performing SET ROLE.
    via=("NOT EXISTS(SELECT 1 FROM pg_catalog.pg_roles c CROSS JOIN pg_catalog.pg_roles r CROSS JOIN "+plist(both(privs))+
         " q(priv)"+attr+" WHERE "+where+"c.rolname IN ('anon','authenticated') AND "
         "pg_catalog.pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND "+
         arg("r.oid","q.priv")+" IS DISTINCT FROM false)")
    # Positive and negative grant-option distinction: owner has implicit grant
    # option, don't misinterpret an explicit ACL row's is_grantable=false.
    positive=("NOT EXISTS(SELECT 1 FROM "+rlist(GRANTEE)+" c(role) CROSS JOIN "+plist(privs)+" q(priv)"+attr+
      " WHERE "+where+arg("c.role","q.priv")+" IS DISTINCT FROM true)")
    no_service_grant=("NOT EXISTS(SELECT 1 FROM "+plist(tuple(x+" WITH GRANT OPTION"for x in privs))+" q(priv)"+attr+
      " WHERE "+where+arg("'service_role'::name","q.priv")+" IS DISTINCT FROM false)")
    if columns:
        column_coverage=("EXISTS(SELECT 1 FROM pg_catalog.pg_attribute a WHERE a.attrelid="+obj+
            " AND a.attnum>0 AND NOT a.attisdropped) AND NOT EXISTS(SELECT 1 FROM pg_catalog.pg_attribute a WHERE a.attrelid="+obj+
            " AND a.attnum>0 AND (a.attisdropped OR a.attacl IS NOT NULL))")
    else:column_coverage="true"
    return "("+" AND ".join((direct,via,positive,no_service_grant,column_coverage))+")"
ROLE_GATE="""(
 (SELECT count(*)=4 FROM pg_catalog.pg_roles WHERE rolname IN ('postgres','service_role','anon','authenticated'))
 AND (SELECT NOT rolsuper AND rolcreatedb AND rolcreaterole AND rolcanlogin AND rolreplication
   AND rolbypassrls AND rolinherit AND rolconnlimit=-1 AND rolvaliduntil IS NULL
   FROM pg_catalog.pg_roles WHERE rolname='postgres') IS TRUE
 AND NOT EXISTS(SELECT 1 FROM pg_catalog.pg_roles WHERE rolname IN ('anon','authenticated') AND
   (rolsuper OR rolcreaterole OR rolbypassrls OR rolreplication))
 AND NOT EXISTS(SELECT 1 FROM pg_catalog.pg_roles WHERE rolname='service_role' AND (rolsuper OR rolcreaterole))
 AND current_setting('session_replication_role')='origin'
)"""
# Official supabase/postgres 29a3c686fa87d94292a93b904f14b79e301bcf51:
# migrations 339def9b / 286eb698 define these two pgrst hooks, f00fffee
# grants existing extensions routines to postgres WITH GRANT OPTION, and
# c9279300 demotes postgres. These exact automatic platform DDL hooks only
# inspect catalog commands and emit local NOTIFY pgrst,'reload schema';
# PostgREST is already removed and existing WORKER denies other clients/listeners.
# No explicit invocation or disabling of any hook. Unknown matching hook HOLD.
HOOK_SOURCE={
 ("pgrst_ddl_watch","ddl_command_end"):"0d19428db507118f0e3a9451ba8aa9a7d2d7ded28c79ada5e830fa7d80ba022b",
 ("pgrst_drop_watch","sql_drop"):"57b57541248ebbe7a864d0dc51336da0426bb6b2beea92b010e6d0edb7847f8b"}
def allowed_hook():
    variants=[]
    for (name,event),digest_body in HOOK_SOURCE.items():
        variants.append("(e.evtname="+literal(name)+" AND e.evtevent="+literal(event)+
          " AND p.proname="+literal(name)+" AND pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p.prosrc,'UTF8')),'hex')="+literal(digest_body)+")")
    return ("(e.evtenabled='O' AND e.evttags IS NULL AND e.evtowner='supabase_admin'::regrole AND p.proowner=e.evtowner"+
      " AND n.nspname='extensions' AND l.lanname='plpgsql' AND p.prokind='f' AND p.pronargs=0"+
      " AND p.pronargdefaults=0 AND p.prorettype='pg_catalog.event_trigger'::regtype AND NOT p.proretset"+
      " AND NOT p.prosecdef AND NOT p.proleakproof AND NOT p.proisstrict AND p.provolatile='v' AND p.proparallel='u'"+
      " AND p.proconfig=ARRAY['search_path=pg_catalog, pg_temp']::text[] AND p.proacl IS NOT NULL"+
      " AND (SELECT array_agg((CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END)||':'||a.is_grantable::text ORDER BY (CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END) COLLATE \"C\") FROM aclexplode(p.proacl) a)=ARRAY['PUBLIC:false','postgres:true','supabase_admin:false']::text[]"+
      " AND NOT EXISTS(SELECT 1 FROM aclexplode(p.proacl) a WHERE a.grantor<>'supabase_admin'::regrole OR a.privilege_type<>'EXECUTE') AND ("+" OR ".join(variants)+"))")
EVENT_GATE=("NOT EXISTS(SELECT 1 FROM pg_catalog.pg_event_trigger e JOIN pg_catalog.pg_proc p ON p.oid=e.evtfoid"+
 " JOIN pg_catalog.pg_namespace n ON p.pronamespace=n.oid JOIN pg_catalog.pg_language l ON p.prolang=l.oid"+
 " WHERE e.evtenabled IN ('O','A') AND e.evtevent IN ('ddl_command_start','ddl_command_end','sql_drop','table_rewrite')"+
 " AND (e.evttags IS NULL OR e.evttags && ARRAY['ALTER TABLE','CREATE TABLE','CREATE POLICY','CREATE FUNCTION','GRANT','REVOKE','CREATE INDEX','ALTER INDEX','DROP INDEX','DROP TABLE','DROP FUNCTION','DROP POLICY']::text[])"+
 " AND "+allowed_hook()+" IS DISTINCT FROM true)")
# Existing omission/network/worker gate must be retained from J62 (not optional).
# This supplement also requires no pg_net/pg_cron functions, active schedules,
# background data, source154 provider branch or other external effect.
ABSENCE="""(
 NOT EXISTS(SELECT 1 FROM pg_catalog.pg_extension WHERE extname IN ('pg_net','pg_cron'))
 AND NOT EXISTS(SELECT 1 FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_namespace n ON n.oid=p.pronamespace
    WHERE n.nspname IN ('net','cron') OR n.nspname='public' AND p.proname='dispatch_background_jobs')
 AND pg_catalog.to_regclass('net.http_request_queue') IS NULL AND pg_catalog.to_regclass('net._http_response') IS NULL
 AND pg_catalog.to_regclass('cron.job') IS NULL AND pg_catalog.to_regclass('cron.job_run_details') IS NULL
 AND NOT EXISTS(SELECT 1 FROM public.background_jobs) AND NOT EXISTS(SELECT 1 FROM public.user_suspensions)
)"""
def routine(sig,rawsha,args,types,defaults,search):
    ref=regfun(sig)
    ck(digest(rawsha)and isinstance(args,tuple)and isinstance(types,tuple)and len(args)==len(types))
    argnames="ARRAY["+",".join(literal(x)for x in args)+"]::text[]"
    typeoids="ARRAY["+",".join(literal(x)+"::pg_catalog.regtype::oid"for x in types)+"]::oid[]"
    defexpr=("pg_catalog.pg_get_expr(p.proargdefaults,0,true) IS NULL" if defaults is None else
             shape.exact_expr("pg_catalog.pg_get_expr(p.proargdefaults,0,true)",defaults))
    return ("EXISTS(SELECT 1 FROM pg_catalog.pg_proc p JOIN pg_catalog.pg_language l ON l.oid=p.prolang WHERE p.oid="+ref+
      " AND p.prokind='f' AND p.proowner='postgres'::regrole AND l.lanname='plpgsql' AND p.prosecdef AND NOT p.proleakproof"+
      " AND NOT p.proisstrict AND NOT p.proretset AND p.provolatile='v' AND p.proparallel='u' AND p.prorettype='pg_catalog.void'::regtype"+
      " AND p.pronargs="+str(len(args))+" AND p.pronargdefaults="+("0"if defaults is None else "1")+
      " AND p.proargnames="+argnames+" AND p.proallargtypes IS NULL AND p.proargmodes IS NULL"+
      " AND ARRAY(SELECT t FROM unnest(p.proargtypes::oid[]) t)="+typeoids+" AND p.provariadic=0 AND p.prosupport=0"+
      " AND p.procost=100 AND p.prorows=0 AND p.proconfig=ARRAY["+literal("search_path="+search)+"]::text[]"+
      " AND "+defexpr+" AND pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p.prosrc,'UTF8')),'hex')="+literal(rawsha)+")")
def receipt_shape():
    t="push_delivery_receipts";r=regtable(t)
    # Preserve exact canonical deparse and exact physical constraint/index keys.
    return [
        shape.exact_table_acl(t,shape.OWNER_ROLES),
        shape.exact_column(t,"job_id","uuid",True,None),
        shape.exact_column(t,"token_hash","text",True,None),
        shape.exact_column(t,"delivered_at","timestamptz",True,"now()"),
        "(SELECT array_agg(attname::text ORDER BY attnum) FROM pg_catalog.pg_attribute WHERE attrelid="+r+" AND attnum>0 AND NOT attisdropped)=ARRAY['job_id','token_hash','delivered_at']::text[]",
        "(SELECT count(*) FROM pg_catalog.pg_attribute WHERE attrelid="+r+" AND attnum>0)=3",
        shape.exact_constraint(t,"push_delivery_receipts_pkey","PRIMARY KEY (job_id, token_hash)"),
        shape.exact_constraint(t,"push_delivery_receipts_job_id_fkey","FOREIGN KEY (job_id) REFERENCES public.background_jobs(id) ON DELETE CASCADE"),
        "EXISTS(SELECT 1 FROM pg_catalog.pg_constraint WHERE conrelid="+r+" AND contype='p' AND conkey=ARRAY[1,2]::smallint[] AND convalidated AND NOT condeferrable AND NOT condeferred)",
        "EXISTS(SELECT 1 FROM pg_catalog.pg_constraint WHERE conrelid="+r+" AND contype='f' AND conkey=ARRAY[1]::smallint[] AND confrelid="+regtable("background_jobs")+
          " AND confkey=ARRAY[1]::smallint[] AND confdeltype='c' AND confupdtype='a' AND confmatchtype='s' AND convalidated AND NOT condeferrable AND NOT condeferred)",
        "(SELECT count(*)=2 FROM pg_catalog.pg_constraint WHERE conrelid="+r+")",
        shape.idx("push_delivery_receipts_pkey",t,True,("job_id","token_hash"),False),
        "EXISTS(SELECT 1 FROM pg_catalog.pg_index WHERE indrelid="+r+" AND indisprimary AND indisunique AND indislive AND indimmediate AND NOT indnullsnotdistinct AND indnkeyatts=2 AND indnatts=2 AND indexprs IS NULL AND indpred IS NULL)",
        "(SELECT count(*)=1 FROM pg_catalog.pg_index WHERE indrelid="+r+")",
        shape.exact_policy(t,"Service manages push receipts","*","true","true",role="service_role"),
        "(SELECT count(*)=1 FROM pg_catalog.pg_policy WHERE polrelid="+r+")",
        "NOT EXISTS(SELECT 1 FROM pg_catalog.pg_trigger WHERE tgrelid="+r+" AND NOT tgisinternal)",
        "NOT EXISTS(SELECT 1 FROM pg_catalog.pg_publication_rel WHERE prrelid="+r+")",
        "NOT EXISTS(SELECT 1 FROM public.push_delivery_receipts)",
        effective(t,False),effective(t,False,True),
    ]
def protected_groups(completed):
    ck(type(completed)is int and completed in (153,154,155))
    vals=("moderation","wishlist")+ (("push",)if completed>=154 else ()) + (("account_deletion",)if completed>=155 else ())
    groups=[
      ("roles",[ROLE_GATE]),("hooks",[EVENT_GATE]),("absence",[ABSENCE]),
      ("jobs_shape",[shape.exact_table_acl("background_jobs",shape.OWNER_ROLES),
        shape.check_in("background_jobs","background_jobs_kind_check","kind",vals),
        shape.check_in("background_jobs","background_jobs_status_check","status",("queued","running","done","failed"))]),
      ("jobs_acl",[effective("background_jobs",False),effective("background_jobs",False,True)]),
    ]
    for label,sig in zip(("notify_acl","claim_acl","finish_acl","wishlist_acl","deletion_acl"),PROTECTED_FN+((ENQUEUE,)if completed>=155 else ())):
        groups.append((label,[shape.exact_function_acl(sig,GRANTEE),effective(sig,True)]))
    groups.append(("notify_body",[routine(PROTECTED_FN[0],BODY112 if completed==153 else BODY154,
       ("p_user","p_title","p_body","p_data"),("uuid","text","text","jsonb"),"'{}'::jsonb","public, extensions")]))
    groups.append(("receipts",[ "to_regclass('public.push_delivery_receipts') IS NULL"] if completed==153 else receipt_shape()))
    groups.append(("overloads",[
      "(SELECT count(*)=1 FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname='notify_push')",
      "(SELECT count(*)="+str(1 if completed>=155 else 0)+" FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname='enqueue_account_deletion')"]))
    if completed>=155:
        groups.append(("deletion_body",[routine(ENQUEUE,BODY155,("p_user_id",),("uuid",),None,"public")]))
    return tuple((label,tuple(items))for label,items in groups)
def bool_sql(checks):
    return ("SELECT ("+" AND\n".join(checks)+") IS TRUE;\n").encode()
def protected_sql(completed):
    return bool_sql([v for _,items in protected_groups(completed) for v in items])

# Additional exact same-run metadata identity frame. Hash only role grant
# graph and event-hook catalog/bodies; never output role names, raw hooks or
# credentials. Event gate above rejects matching enabled hooks until reviewed.
ID_CAP=1024
ID_SQL=b"""SELECT pg_catalog.json_build_array(
 pg_catalog.to_regclass('public.background_jobs')::oid::bigint,
 pg_catalog.to_regclass('public.user_suspensions')::oid::bigint,
 pg_catalog.to_regprocedure('public.notify_push(uuid,text,text,jsonb)')::oid::bigint,
 pg_catalog.to_regclass('public.push_delivery_receipts')::oid::bigint,
 pg_catalog.to_regprocedure('public.enqueue_account_deletion(uuid)')::oid::bigint,
 pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(pg_catalog.jsonb_build_array(
  (SELECT pg_catalog.jsonb_agg(pg_catalog.jsonb_build_array(oid,rolname,rolsuper,rolinherit,rolcreaterole,rolcreatedb,rolcanlogin,rolreplication,rolbypassrls,rolconnlimit,rolvaliduntil) ORDER BY oid) FROM pg_catalog.pg_roles),
  (SELECT pg_catalog.jsonb_agg(pg_catalog.jsonb_build_array(roleid,member,grantor,admin_option,inherit_option,set_option) ORDER BY roleid,member,grantor) FROM pg_catalog.pg_auth_members)
 )::text,'UTF8')),'hex'),
 pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(
  coalesce((SELECT pg_catalog.jsonb_agg(pg_catalog.jsonb_build_array(e.oid,e.evtname,e.evtevent,e.evtowner,e.evtfoid,e.evtenabled,e.evttags,p.proowner,p.proconfig,p.proacl,p.prosecdef,p.prolang,
  pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p.prosrc,'UTF8')),'hex')) ORDER BY e.oid)
  FROM pg_catalog.pg_event_trigger e JOIN pg_catalog.pg_proc p ON p.oid=e.evtfoid),'[]'::jsonb)::text,'UTF8')),'hex'))::text;
"""
@dataclass(frozen=True)
class Identity:
    jobs:int
    suspensions:int
    notify:int
    receipts:object
    deletion:object
    roles:str
    hooks:str
def oid(x):return type(x)is int and 1<=x<=4294967295
def parse_id(raw,completed):
    import json
    ck(type(completed)is int and completed in (153,154,155) and type(raw)is bytes and 1<len(raw)<ID_CAP and raw.endswith(b"\n") and raw.count(b"\n")==1)
    a=json.loads(raw);ck(type(a)is list and len(a)==7 and all(oid(x)for x in a[:3])and digest(a[5])and digest(a[6]))
    ck((oid(a[3])if completed>=154 else a[3] is None)and(oid(a[4])if completed>=155 else a[4] is None))
    ck(a[0]!=a[1] and (a[3] is None or a[3] not in (a[0],a[1])) and(a[4] is None or a[4]!=a[2]))
    return Identity(*a)
def check_ids(i,b,a):
    ck(type(i)is int and i in (154,155)and isinstance(b,Identity)and isinstance(a,Identity))
    ck((b.jobs,b.suspensions,b.notify,b.roles,b.hooks)==(a.jobs,a.suspensions,a.notify,a.roles,a.hooks))
    if i==154:ck(b.receipts is None and oid(a.receipts)and b.deletion is None and a.deletion is None)
    else:ck(oid(b.receipts)and b.receipts==a.receipts and b.deletion is None and oid(a.deletion))
    return True
def fresh_same(observed,readback):
    ck(isinstance(observed,Identity)and observed==readback)
    return True
