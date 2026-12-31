"""Held read-only capture plan: metadata SQL *text generation*, never dispatch.
No write statements, session/GUC/role changes, SQL/worker execution or live binding.
"""
import json
import j65_receipts as model
import j65_meta as m
from j61_shape import lit
ck=m.ck

SIGNATURES=('recommended_items(uuid,integer)','conversation_page(text,integer,timestamptz,uuid)',
            'my_unread_count()','validate_item_media_url()','claim_background_jobs(integer)',
            'finish_background_job(uuid,uuid,boolean,text)','is_user_suspended(uuid)',
            'set_staff_role(uuid,uuid,public.app_role)')
STOCK_CAP=1048576
TARGET_CAP=8192
# Independent raw target frame covers every retained field of pg_proc;
# only the body and exact default-expression offset-bearing source are
# separately pinned. Owner/ACL/security are not dropped.
def target_sql(stage):
    ck(type(stage)is int and stage in model.STAGES)
    names=SIGNATURES[:-1] if stage==157 else SIGNATURES
    v=','.join('('+str(i)+','+lit('public.'+sig)+')'for i,sig in enumerate(names))
    return ("WITH wanted(i,sig) AS (VALUES "+v+"), rows AS ("
      "SELECT w.i,p.oid::bigint,p.prosecdef,encode(sha256(convert_to(p.prosrc,'UTF8')),'hex') body,"
      "encode(sha256(convert_to((to_jsonb(p)-'oid'-'prosrc'-'proargdefaults')::text,'UTF8')),'hex') other,"
      "pg_get_expr(p.proargdefaults,0,true) defaults FROM wanted w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
      "SELECT json_agg(json_build_array(i,oid,prosecdef,body,other,defaults) ORDER BY i)::text FROM rows;\n").encode()
def parse_targets(raw,stage):
    ck(type(raw)is bytes and 1<len(raw)<TARGET_CAP and raw.endswith(b'\n') and raw.count(b'\n')==1)
    v=json.loads(raw);ck(type(v)is list)
    out=[]
    for i,r in enumerate(v):
        ck(type(r)is list and len(r)==6 and type(r[0])is int and r[0]==i and i<len(model.FIXED))
        out.append((model.FIXED[i],*r[1:]))
    out=tuple(out);model.target_rows(stage,out);return out

STOCK_SQL=b"""WITH rows AS (
 SELECT json_agg(to_jsonb(p)::text ORDER BY p.oid)::text AS body
 FROM pg_catalog.pg_policy p WHERE p.polrelid='storage.objects'::regclass
) SELECT CASE WHEN octet_length(body)<1048575 THEN body ELSE 'HOLD' END FROM rows;
"""
def parse_stock(raw):
    ck(type(raw)is bytes and 1<len(raw)<STOCK_CAP and raw.endswith(b'\n')and raw.count(b'\n')==1)
    rows=json.loads(raw);ck(type(rows)is list and 0<len(rows)<=512 and all(type(x)is str for x in rows))
    return tuple(x.encode()for x in rows)

def physical_indexes(stage):
    ck(type(stage)is int and stage in model.STAGES)
    checks=[]
    for name,cols,opts,typ,classes in (
      ('items_active_recent_cursor_idx',('created_at','id'),(3,3),('timestamptz','uuid'),('timestamptz_ops','uuid_ops')),
      ('items_active_category_cursor_idx',('category','created_at','id'),(0,3,3),('text','timestamptz','uuid'),('text_ops','timestamptz_ops','uuid_ops'))):
        rel=lit('public.'+name)
        if stage<159:checks.append("to_regclass("+rel+") IS NULL");continue
        n=len(cols)
        cond=["i.indexrelid="+rel+"::regclass","i.indrelid='public.items'::regclass","am.amname='btree'",
           "i.indnkeyatts="+str(n),"i.indnatts="+str(n),"i.indisvalid","i.indisready","i.indislive","i.indimmediate",
           "NOT i.indisunique","NOT i.indisprimary","NOT i.indisexclusion","NOT i.indisreplident","i.indexprs IS NULL"]
        for j,(col,opt,t,cls)in enumerate(zip(cols,opts,typ,classes)):
            a='a'+str(j);o='o'+str(j)
            cond.append("EXISTS(SELECT 1 FROM pg_attribute "+a+" JOIN pg_opclass "+o+
              " ON "+o+".oid=i.indclass["+str(j)+"] JOIN pg_namespace ns ON ns.oid="+o+".opcnamespace WHERE "+
              a+".attrelid=i.indrelid AND "+a+".attnum=i.indkey["+str(j)+"] AND NOT "+a+".attisdropped AND "+
              a+".attname="+lit(col)+" AND "+a+".atttypid="+lit(t)+"::regtype AND i.indoption["+str(j)+"]="+str(opt)+
              " AND i.indcollation["+str(j)+"]="+a+".attcollation AND "+o+".opcname="+lit(cls)+" AND ns.nspname='pg_catalog' AND "+
              o+".opcmethod=am.oid AND "+o+".opcdefault AND "+o+".opcintype="+lit(t)+"::regtype)")
        checks.append("EXISTS(SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_am am ON am.oid=c.relam WHERE "+" AND ".join(cond)+")")
    return tuple(checks)+(m.cursor_shape()if stage>=159 else ())
# Exact source-derived current-session policy delegation guard, copied from
# pinned J64 outer recipe without changing any of its existing checks.
def same_session_delegation():
    raw=(
      "auth.audit_log_entries","auth.flow_state","auth.identities","auth.instances","auth.mfa_amr_claims","auth.mfa_challenges",
      "auth.mfa_factors","auth.oauth_clients","auth.one_time_tokens","auth.refresh_tokens","auth.saml_providers",
      "auth.saml_relay_states","auth.sessions","auth.sso_domains","auth.sso_providers","auth.users","realtime.messages",
      "realtime.subscription","storage.buckets","storage.buckets_analytics","storage.objects","storage.prefixes",
      "storage.s3_multipart_uploads","storage.s3_multipart_uploads_parts")
    return (
      "'supautils'=any(regexp_split_to_array(replace(current_setting('session_preload_libraries'),'\"',''),'[[:space:]]*,[[:space:]]*'))",
      "current_setting('supautils.policy_grants',true) is not null and exists(select 1 from pg_settings where name='supautils.policy_grants')",
      "coalesce(current_setting('supautils.policy_grants',true)::jsonb="+lit(json.dumps({'postgres':list(raw)},separators=(',',':')))+"::jsonb,false)",
      "coalesce((current_setting('supautils.policy_grants',true)::jsonb->'postgres') ? 'storage.objects',false)",
      "coalesce((current_setting('supautils.policy_grants',true)::jsonb->'postgres') ? 'storage.buckets',false)",
      "exists(select 1 from pg_settings where name='supautils.version' and setting='4.0.1' and context='internal')",
      "exists(select 1 from pg_settings where name='supautils.policy_grants' and context='sighup')",
      "coalesce(current_setting('supautils.privileged_extensions_superuser',true)='supabase_admin',false)",
      "pg_has_role('postgres','supabase_storage_admin','MEMBER') IS FALSE",
      "pg_has_role('postgres','supabase_storage_admin','SET') IS FALSE",
      "pg_has_role('postgres','supabase_storage_admin','USAGE') IS FALSE",
      "exists(select 1 from pg_class where oid=to_regclass('auth.users') and pg_get_userbyid(relowner)='supabase_auth_admin')",
      "((select count(*)=3 and bool_and(pg_get_userbyid(proowner)='supabase_auth_admin') from pg_proc where oid in (to_regprocedure('auth.uid()'),to_regprocedure('auth.role()'),to_regprocedure('auth.email()'))) IS TRUE)",
      "((select count(*)=2 and bool_and(pg_get_userbyid(relowner)='supabase_storage_admin') from pg_class where oid in (to_regclass('storage.buckets'),to_regclass('storage.objects'))) IS TRUE)",
      "exists(select 1 from pg_proc where oid=to_regprocedure('storage.foldername(text)') and pg_get_userbyid(proowner)='supabase_storage_admin')",
    )

def new_groups(stage):
    ck(type(stage)is int and stage in model.STAGES)
    staff=(("to_regprocedure('public.set_staff_role(uuid,uuid,public.app_role)') IS NULL",
      "(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname='set_staff_role')=0") if stage==157 else m.staff_shape())
    suspension=(m.shape.exact_function_acl(m.SUSPENSION,m.shape.FALL),m.security_shape()[-1],m.staff_shape()[-1])
    return (('storage_delegation',same_session_delegation()),('suspension',suspension),('staff',staff),
            ('index_shape',physical_indexes(stage)),('worker_shape',m.worker_shape(stage)))
