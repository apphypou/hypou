"""App-schema invariance relative to separately verified J59. Read only, bounded data-free frames."""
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
W='wishlist_items';M='wishlist_item_matches'
I='items';P='item_images';V='item_videos';T='matches'
A,C,D={},{},{}
for i in range(138,145):A[i],C[i],D[i]=set(),set(),set()
C[138]={fn('has_role(uuid,public.app_role)')}
A[139]={pub('relation',W),pub('relation',M),fn('normalize_wishlist_text(text)'),fn('notify_on_wishlist_item()'),pub('trigger',I,'notify_on_wishlist_item'),pub('trigger',W,'update_wishlist_items_updated_at')}
A[139]|=keys('column',W,'id|user_id|name|category|brand_model|details|is_active|created_at|updated_at')|keys('column',M,'id|wish_id|item_id|created_at')
A[139]|=keys('constraint',W,'wishlist_items_pkey|wishlist_items_user_id_fkey|wishlist_items_name_check')|keys('constraint',M,'wishlist_item_matches_pkey|wishlist_item_matches_wish_id_fkey|wishlist_item_matches_item_id_fkey|wishlist_item_matches_wish_id_item_id_key')
A[139]|=keys('index',W,'wishlist_items_pkey|wishlist_items_active_lookup_idx')|keys('index',M,'wishlist_item_matches_pkey|wishlist_item_matches_wish_id_item_id_key')
A[139]|={pub('policy',W,'Users can '+v+' own wishlist items') for v in ('view','insert','update','delete')}|{pub('policy',M,'Users can view own wishlist matches')}
A[140]=keys('column',I,'moderation_reason|moderation_reason_code|moderation_model|moderated_at')|{fn('enforce_item_moderation_status()'),fn('item_media_requires_moderation()'),pub('trigger',I,'enforce_item_moderation_status'),pub('trigger',P,'item_images_require_moderation'),pub('trigger',V,'item_videos_require_moderation')}
C[140]={pub('column',I,'status')}
A[141]={pub('constraint',T,'matches_cash_only_requires_amount'),pub('index',T,'matches_one_open_cash_offer_per_buyer_item')}
C[141]={fn(f) for f in ('get_my_matches()','handle_trade_completion()','create_proposal(uuid[],uuid,integer)','notify_on_match()','cancel_match(uuid)')}|{pub('column',T,'item_a_id')}
A[142]={fn('close_matches_for_deleted_item()'),pub('trigger',I,'close_matches_for_deleted_item')}
C[142]={fn('deactivate_items_on_trade_completion()')}
A[143]={pub('index',T,'matches_one_open_item_pair'),pub('trigger',I,'notify_on_wishlist_item_activated'),pub('trigger',P,'validate_item_image_url'),pub('trigger',V,'validate_item_video_url'),pub('policy',V,'Users can update own videos'),fn('validate_item_media_url()')}
C[143]={fn('create_proposal(uuid[],uuid,integer)'),fn('enforce_matches_update_guard()'),fn('item_media_requires_moderation()'),pub('trigger',P,'item_images_require_moderation'),pub('trigger',V,'item_videos_require_moderation')}
D[143]={pub(k,T,'matches_items_unique') for k in ('index','constraint')}|{pub('trigger',I,'notify_on_wishlist_item')}|{('policy','storage','objects','Users can '+v+' '+f) for v in ('update','delete') for f in ('item images','own item videos')}
A[144]={fn('replace_user_categories(uuid,text[])')}
C[144]={fn('validate_item_media_url()'),pub('trigger',V,'item_videos_require_moderation')}
# Separate owner/ACL fingerprints: replacement of a routine body is never license
# to change its permissions. Only the migration's explicit REVOKE/GRANT can change
# existing ACL (#141 three-arg create_proposal). New ACLs verified by shape.
for i in range(138,145):
 A[i]|={('function_acl',)+k[1:] for k in A[i] if k[0]=='function'}
C[141].add(('function_acl','public','create_proposal','uuid[],uuid,integer'))
def check_delta(ordinal,before,after):
 if type(ordinal) is not int or ordinal not in A: raise ValueError('catalog ordinal')
 b=set(before);a=set(after)
 if (a-b,b-a,{k for k in a&b if after[k]!=before[k]})!=(A[ordinal],D[ordinal],C[ordinal]):raise ValueError('catalog delta')
 return True

# Exact stable key digest from J59 logical model (#137), for the known 37 relations.
# The immediately preceding J59 adapter verifies VALUES too, not merely names.
_BASE_TABLES=frozenset(['acquisition_attribution', 'admin_audit_logs', 'ai_validation_throttle', 'beta_testers', 'blocked_users', 'call_sessions', 'conversation_archives', 'conversation_hype_states', 'conversations', 'device_tokens', 'favorites', 'incident_updates', 'item_images', 'item_videos', 'items', 'marketing_spend', 'match_items', 'matches', 'messages', 'notifications', 'nps_responses', 'observability_events', 'product_events', 'profile_directory', 'profiles', 'ratings', 'reports', 'site_settings', 'swipes', 'system_incidents', 'uptime_checks', 'user_app_presence', 'user_categories', 'user_roles', 'user_suspensions', 'video_likes', 'waitlist'])
_BASE_SHA='0cbc8ffccf8944867548b0c58b3c4df4c024fec6f6a8b1dcfb0ffec2f0629a70'
_BASE_TYPES=frozenset(('relation','column','constraint','index','policy','trigger'))
def check_base(snap):
 relevant=[k for k in snap if (k[1]=='public' and k[2] in _BASE_TABLES and k[0] in _BASE_TYPES) or k[:3]==('policy','storage','objects')]
 got=hashlib.sha256(json.dumps(sorted(relevant),separators=(',',':')).encode()).hexdigest()
 if got!=_BASE_SHA:raise ValueError('catalog base')
 if any(k[0]=='relation' and k[1]=='public' and k[2] in (W,M) for k in snap):raise ValueError('catalog ahead')
 return True
