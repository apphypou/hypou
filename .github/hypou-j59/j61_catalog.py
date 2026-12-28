"""App-schema invariance relative to separately verified J60. Read only, bounded data-free frames."""
import json,re,hashlib

# Stable object keys and logical metadata, not physical OIDs of recreated triggers.
# Non-public relations in scope are projected too; NO app/client routines are evaluated.
_QUERY = """
WITH ns AS (
 SELECT oid,nspname::text AS n FROM pg_catalog.pg_namespace WHERE nspname IN ('public','storage','auth')
), r AS (
 SELECT c.*, n FROM pg_catalog.pg_class c JOIN ns ON ns.oid=c.relnamespace
 WHERE c.relkind IN ('r','p','v','m','S')
), facts(k,s,t,x,v) AS (
 SELECT 'relation',n,relname::text,''::text,jsonb_build_array(relkind,relowner,relacl,relrowsecurity,relforcerowsecurity,relreplident,reloptions,relpersistence,relam,relispartition,
   CASE WHEN relkind IN ('v','m') THEN pg_catalog.pg_get_viewdef(oid) END) FROM r
 UNION ALL SELECT 'column',n,relname,a.attname,jsonb_build_array(a.attnum,a.atttypid,a.atttypmod,a.attcollation,a.attnotnull,a.attidentity,a.attgenerated,a.attacl,a.attstorage,a.attcompression,
    pg_catalog.pg_get_expr(d.adbin,d.adrelid)) FROM r JOIN pg_catalog.pg_attribute a ON a.attrelid=r.oid AND a.attnum>0 AND NOT a.attisdropped LEFT JOIN pg_catalog.pg_attrdef d ON d.adrelid=r.oid AND d.adnum=a.attnum
 UNION ALL SELECT 'constraint',n,relname,c.conname,jsonb_build_array(c.contype,c.condeferrable,c.condeferred,c.convalidated,pg_catalog.pg_get_constraintdef(c.oid)) FROM r JOIN pg_catalog.pg_constraint c ON c.conrelid=r.oid
 UNION ALL SELECT 'index',n,r.relname,c.relname,jsonb_build_array(i.indisvalid,i.indisready,i.indislive,i.indisreplident,c.reloptions,pg_catalog.pg_get_indexdef(c.oid)) FROM r JOIN pg_catalog.pg_index i ON i.indrelid=r.oid JOIN pg_catalog.pg_class c ON c.oid=i.indexrelid
 UNION ALL SELECT 'policy',n,relname,p.polname,jsonb_build_array(p.polcmd,p.polpermissive,p.polroles,pg_catalog.pg_get_expr(p.polqual,r.oid),pg_catalog.pg_get_expr(p.polwithcheck,r.oid)) FROM r JOIN pg_catalog.pg_policy p ON p.polrelid=r.oid
 UNION ALL SELECT 'trigger',n,relname,g.tgname,jsonb_build_array(g.tgenabled,g.tgfoid,g.tgtype,g.tgattr::text,pg_catalog.pg_get_triggerdef(g.oid)) FROM r JOIN pg_catalog.pg_trigger g ON g.tgrelid=r.oid AND NOT g.tgisinternal
 UNION ALL SELECT 'function',n,p.proname,replace(pg_catalog.oidvectortypes(p.proargtypes),', ',','),to_jsonb(p)-'oid' FROM ns JOIN pg_catalog.pg_proc p ON p.pronamespace=ns.oid
 UNION ALL SELECT 'function_acl',n,p.proname,replace(pg_catalog.oidvectortypes(p.proargtypes),', ',','),jsonb_build_array(p.proowner,p.proacl) FROM ns JOIN pg_catalog.pg_proc p ON p.pronamespace=ns.oid
 UNION ALL SELECT 'enum',n,t.typname,'',jsonb_build_array(t.typowner,t.typacl,(SELECT jsonb_agg(e.enumlabel ORDER BY e.enumsortorder) FROM pg_catalog.pg_enum e WHERE e.enumtypid=t.oid)) FROM ns JOIN pg_catalog.pg_type t ON t.typnamespace=ns.oid WHERE t.typtype='e'
 UNION ALL SELECT 'sequence',n,relname,'',to_jsonb(q)-'seqrelid' FROM r JOIN pg_catalog.pg_sequence q ON q.seqrelid=r.oid
 UNION ALL SELECT 'publication',n,relname,p.pubname,jsonb_build_array(pr.prattrs::text,pg_catalog.pg_get_expr(pr.prqual,r.oid)) FROM r JOIN pg_catalog.pg_publication_rel pr ON pr.prrelid=r.oid JOIN pg_catalog.pg_publication p ON p.oid=pr.prpubid
 UNION ALL SELECT 'defaultACL',n,sd.defaclrole::text,sd.defaclobjtype::text,to_jsonb(sd.defaclacl) FROM ns JOIN pg_catalog.pg_default_acl sd ON sd.defaclnamespace=ns.oid
), 
 slim AS (
  SELECT k,s,t,x,encode(sha256(convert_to(v::text,'UTF8')),'hex') AS h FROM facts
 ), outrows AS (
 SELECT k,s,t,x,h FROM slim WHERE s='public' OR (s='storage' AND k='policy' AND t='objects')
 UNION ALL SELECT 'unchanged',s,k,'',encode(sha256(convert_to(jsonb_agg(jsonb_build_array(t,x,h) ORDER BY t COLLATE "C",x COLLATE "C")::text,'UTF8')),'hex')
 FROM slim WHERE s<>'public' AND NOT (s='storage' AND k='policy' AND t='objects') GROUP BY s,k
), payload AS (SELECT json_agg(json_build_array(k,s,t,x,h) ORDER BY k COLLATE "C",s COLLATE "C",t COLLATE "C",x COLLATE "C")::text AS body FROM outrows)
SELECT CASE WHEN octet_length(body) < 262144 THEN body ELSE 'HOLD' END FROM payload;
"""
_CAP=262145
def frames():
 return ((b'SET LOCAL search_path=pg_catalog;\n'+_QUERY.encode(),_CAP),)
def parse(lines):
 if type(lines) is not tuple or len(lines)!=1 or not isinstance(lines[0],bytes) or not lines[0].endswith(b'\n') or lines[0].count(b'\n')!=1 or len(lines[0])>=_CAP:raise ValueError('catalog frame')
 rows=json.loads(lines[0]);snap={}
 if type(rows) is not list or not 20<=len(rows)<=2048: raise ValueError('catalog rows')
 for e in rows:
  if type(e) is not list or len(e)!=5 or any(type(x) is not str or len(x)>512 for x in e) or not re.fullmatch('[0-9a-f]{64}',e[4]): raise ValueError('catalog row')
  k=tuple(e[:4])
  if k in snap:raise ValueError('catalog duplicate')
  snap[k]=e[4]
 return snap

def pub(k,t,x=''):return(k,'public',t,x)
def fn(s):
 n,args=s.rstrip(')').split('(')
 return pub('function',n,args)
def keys(kind,t,names):return {pub(kind,t,x) for x in names.split('|')}

T='matches';M='match_items';CNS='ai_consent_receipts';J='background_jobs';MSG='messages';W='wishlist_items'
A,C,D={},{},{}
for i in range(145,152):A[i],C[i],D[i]=set(),set(),set()
# INSERT had already been revoked at #137; new repeated REVOKE is non-mutating.
D[145]={pub('policy',T,'Users can insert proposals'),pub('policy',M,'Match participants can insert match_items'),fn('create_proposal(uuid[],uuid)')}
A[146]=keys('index',MSG,'messages_preview_cursor_idx|messages_history_cursor_idx|messages_unread_idx')|{fn('conversation_page(text,integer,timestamp with time zone,uuid)'),fn('my_unread_count()')}
A[147]={pub('relation',CNS),pub('policy',CNS,'Users read their AI consent receipts'),pub('index',CNS,'ai_consent_receipts_pkey')}
A[147]|=keys('column',CNS,'user_id|purpose|version|granted_at')|keys('constraint',CNS,'ai_consent_receipts_pkey|ai_consent_receipts_user_id_fkey|ai_consent_receipts_purpose_check')
A[148]={pub('relation',J),pub('policy',J,'Service manages background jobs'),fn('claim_background_jobs(integer)'),fn('finish_background_job(uuid,uuid,boolean,text)')}
A[148]|=keys('column',J,'id|kind|dedupe_key|payload|status|attempts|available_at|locked_until|lock_token|last_error|created_at|finished_at')
A[148]|=keys('constraint',J,'background_jobs_pkey|background_jobs_kind_check|background_jobs_dedupe_key_key|background_jobs_status_check')
A[148]|=keys('index',J,'background_jobs_pkey|background_jobs_dedupe_key_key|background_jobs_pending_idx')
A[149]={pub('column',MSG,'recipient_id'),fn('set_message_recipient()'),pub('trigger',MSG,'set_message_recipient'),pub('index',MSG,'messages_recipient_unread_idx')}
# #150 is_staff body and all flags exactly match #136, so only has_role differs.
C[150]={fn('has_role(uuid,public.app_role)')}
A[151]={fn('process_wishlist_batch(uuid,timestamp with time zone,uuid)'),pub('index',W,'wishlist_active_cursor_idx')}
C[151]={fn('notify_on_wishlist_item()'),pub('constraint',J,'background_jobs_kind_check')}
for i in range(145,152):
 A[i]|={('function_acl',)+k[1:] for k in A[i] if k[0]=='function'}
 D[i]|={('function_acl',)+k[1:] for k in D[i] if k[0]=='function'}
def check_delta(ordinal,before,after):
 if type(ordinal) is not int or ordinal not in A: raise ValueError('catalog ordinal')
 b=set(before);a=set(after)
 if (a-b,b-a,{k for k in a&b if after[k]!=before[k]})!=(A[ordinal],D[ordinal],C[ordinal]):raise ValueError('catalog delta')
 return True
# Exact public table, column, constraint, index, policy & trigger directory
# derived from the actual J59 verified model and all actual J60 deltas.
_BASE_TABLES=frozenset(['acquisition_attribution', 'admin_audit_logs', 'ai_validation_throttle', 'beta_testers', 'blocked_users', 'call_sessions', 'conversation_archives', 'conversation_hype_states', 'conversations', 'device_tokens', 'favorites', 'incident_updates', 'item_images', 'item_videos', 'items', 'marketing_spend', 'match_items', 'matches', 'messages', 'notifications', 'nps_responses', 'observability_events', 'product_events', 'profile_directory', 'profiles', 'ratings', 'reports', 'site_settings', 'swipes', 'system_incidents', 'uptime_checks', 'user_app_presence', 'user_categories', 'user_roles', 'user_suspensions', 'video_likes', 'waitlist', 'wishlist_item_matches', 'wishlist_items'])
_BASE_SHA='a7cb23cb06c4f053905f8f0dd7e9fa23f8cd030f562a275bde7c8be5954ce9c2'
_BASE_TYPES=frozenset(('relation','column','constraint','index','policy','trigger'))
def check_base(snap):
 relevant=[k for k in snap if (k[1]=='public' and k[2] in _BASE_TABLES and k[0] in _BASE_TYPES) or k[:3]==('policy','storage','objects')]
 got=hashlib.sha256(json.dumps(sorted(relevant),separators=(',',':')).encode()).hexdigest()
 if got!=_BASE_SHA:raise ValueError('catalog base')
 if any(k[0]=='relation' and k[1]=='public' and k[2] in (CNS,J) for k in snap):raise ValueError('catalog ahead')
 return True
