"""Additional read-only catalog/sterility probes. Not a replacement for full pre/post diff."""
import re
def lit(s):return "'"+s.replace("'","''")+"'"
def trigger(table,name,fn,bits,columns=(),when=False):
    return ("EXISTS (SELECT 1 FROM pg_catalog.pg_trigger t WHERE t.tgrelid="+lit("public."+table)+"::regclass AND t.tgname="+lit(name)
      +" AND NOT t.tgisinternal AND t.tgenabled='O' AND t.tgfoid="+lit("public."+fn+"()")+"::regprocedure AND t.tgtype="+str(bits)
      +" AND (t.tgqual IS NOT NULL)="+str(when).lower()
      +" AND ARRAY(SELECT a.attname::text FROM unnest(t.tgattr::smallint[]) WITH ORDINALITY s(n,i) JOIN pg_catalog.pg_attribute a ON a.attrelid=t.tgrelid AND a.attnum=s.n ORDER BY s.i)=ARRAY["+",".join(map(lit,columns))+"]::text[])")
def idx(name,table,unique,cols,partial=False):
    return ("EXISTS (SELECT 1 FROM pg_catalog.pg_index i WHERE i.indexrelid="+lit("public."+name)+"::regclass AND i.indrelid="+lit("public."+table)
       +"::regclass AND i.indisvalid AND i.indisready AND i.indisunique="+str(unique).lower()+" AND (i.indpred IS NOT NULL)="+str(partial).lower()
       +" AND ARRAY(SELECT a.attname::text FROM unnest(i.indkey::smallint[]) WITH ORDINALITY s(n,k) JOIN pg_catalog.pg_attribute a ON a.attrelid=i.indrelid AND a.attnum=s.n ORDER BY s.k)=ARRAY["+",".join(map(lit,cols))+"]::text[])")
def no_rows(tables):
    return ["NOT EXISTS (SELECT 1 FROM "+t+")" for t in tables]
def exact_function_acl(signature,grantees):
    # Explicit ACL rows only; owner, grantor, privilege and grant-option are all checked.
    f=lit('public.'+signature)+'::regprocedure'
    want='ARRAY['+','.join(map(lit,sorted(grantees)))+']::text[]'
    return ("EXISTS(SELECT 1 FROM pg_proc p WHERE p.oid="+f+
        " AND p.proowner='postgres'::regrole AND p.proacl IS NOT NULL "+
        "AND (SELECT array_agg(CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END ORDER BY (CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END) COLLATE \"C\") FROM aclexplode(p.proacl) a)="+want+
        " AND NOT EXISTS(SELECT 1 FROM aclexplode(p.proacl) a WHERE a.grantor<>'postgres'::regrole OR a.privilege_type<>'EXECUTE' OR a.is_grantable))")

ALL_PRIVS=('DELETE','INSERT','MAINTAIN','REFERENCES','SELECT','TRIGGER','TRUNCATE','UPDATE')
def exact_table_acl(table,privs):
    ref=lit('public.'+table)+'::regclass'
    want='ARRAY['+','.join(lit(r+':'+p) for r in sorted(privs) for p in sorted(privs[r]))+']::text[]'
    return ("EXISTS(SELECT 1 FROM pg_class c WHERE c.oid="+ref+" AND c.relowner='postgres'::regrole AND c.relkind='r' AND c.relrowsecurity AND NOT c.relforcerowsecurity AND c.relacl IS NOT NULL "+
        "AND (SELECT array_agg(pg_get_userbyid(a.grantee)::text||':'||a.privilege_type ORDER BY (pg_get_userbyid(a.grantee)::text||':'||a.privilege_type) COLLATE \"C\") FROM aclexplode(c.relacl) a)="+want+
        " AND NOT EXISTS(SELECT 1 FROM aclexplode(c.relacl) a WHERE a.grantee=0 OR a.grantor<>'postgres'::regrole OR a.is_grantable))")

PATTERN="[[:space:]]+(?=(?:[^']*'[^']*')*[^']*$)"
def normalized(expr):
    # Remove only whitespace outside SQL string literals; never conflate literal values.
    return "regexp_replace("+expr+","+lit(PATTERN)+",'','g')"
def expected_normalized(value):
    return re.sub(PATTERN.replace("[[:space:]]",r"\s"),"",value)

def exact_expr(expr,expected,variants=()):
    # Only whitespace removed. Explicit equivalent pretty-printer alternatives, no
    # parenthesis erasure, name removal, function invocations or loose regex matching.
    if expected is None:return expr+" IS NULL"
    s=(expected,)+tuple(variants)
    forms=set()
    for v in s:
        v=expected_normalized(v)
        forms.update((v,'('+v+')'))
    return normalized(expr)+" IN ("+','.join(lit(x) for x in sorted(forms))+')'

def exact_policy(table,name,cmd,using,with_check,uv=(),cv=(),role="authenticated"):
    return ("EXISTS(SELECT 1 FROM pg_policy p WHERE p.polrelid="+lit('public.'+table)+"::regclass AND p.polname="+lit(name)+" AND p.polcmd="+lit(cmd)+" AND p.polpermissive AND p.polroles=ARRAY["+lit(role)+"::regrole::oid] AND "+
        exact_expr("pg_get_expr(p.polqual,p.polrelid,true)",using,uv)+" AND "+exact_expr("pg_get_expr(p.polwithcheck,p.polrelid,true)",with_check,cv)+")")

def exact_column(table,name,typ,nn,default):
    return ("EXISTS(SELECT 1 FROM pg_attribute a LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum WHERE a.attrelid="+lit('public.'+table)+"::regclass AND a.attname="+lit(name)+" AND a.attnum>0 AND NOT a.attisdropped AND a.atttypid="+lit(typ)+"::regtype AND a.attnotnull="+str(nn).lower()+
        " AND a.atttypmod=-1 AND a.attacl IS NULL AND a.attidentity='' AND a.attgenerated='' AND "+
        exact_expr("pg_get_expr(d.adbin,d.adrelid,true)",default)+")")
def exact_constraint(table,name,definition,variants=()):
    return ("EXISTS(SELECT 1 FROM pg_constraint c WHERE c.conrelid="+lit('public.'+table)+"::regclass AND c.conname="+lit(name)+" AND c.convalidated AND NOT c.condeferrable AND NOT c.condeferred AND "+
        exact_expr("pg_get_constraintdef(c.oid,true)",definition,variants)+")")
def exact_index_predicate(name,expr,variants=()):
    return ("EXISTS(SELECT 1 FROM pg_index i WHERE i.indexrelid="+lit('public.'+name)+"::regclass AND "+exact_expr("pg_get_expr(i.indpred,i.indrelid,true)",expr,variants)+")")
FALL=('PUBLIC','anon','authenticated','postgres','service_role')
OWN=('postgres','service_role')
AUTH=('authenticated','postgres','service_role')
OWNER_ROLES={r:ALL_PRIVS for r in OWN}
def existing_acl(table,restricted):
    return exact_table_acl(table,dict(OWNER_ROLES,anon=restricted,authenticated=restricted))
def any_expr(col,vals):
    return col+" = ANY (ARRAY["+", ".join(lit(v)+"::text" for v in vals)+"])"
def check_in(table,name,col,vals):
    return exact_constraint(table,name,"CHECK ("+any_expr(col,vals)+")")
def exact_indexdef(name,table,entries,predicate=None):
    # pg_get_indexdef pretty deparse retains order, method, and exact WHERE expression.
    # read-only PG17 catalog extraction, no index/function invocation.
    q="CREATE INDEX "+name+" ON public."+table+" USING btree ("+", ".join(entries)+")"
    forms=()
    if predicate:
        q+=" WHERE ("+predicate+")"
        forms=(q.replace(" WHERE ("+predicate+")"," WHERE "+predicate),)
    return ("EXISTS(SELECT 1 FROM pg_index i WHERE i.indexrelid="+lit('public.'+name)+"::regclass AND "+
        exact_expr("pg_get_indexdef(i.indexrelid,0,true)",q,forms)+")")
def absent(kind,qualified):
    return ("to_reg"+kind+"("+lit(qualified)+") IS NULL")

ORDS={i:[] for i in range(145,152)}
ORDS[145]=[existing_acl('matches',('MAINTAIN','REFERENCES','SELECT','TRIGGER','TRUNCATE','UPDATE')),
    existing_acl('match_items',('MAINTAIN','REFERENCES','SELECT','TRIGGER','TRUNCATE')),
    absent('procedure','public.create_proposal(uuid[],uuid)'),exact_function_acl('create_proposal(uuid[],uuid,integer)',AUTH),
    "NOT EXISTS(SELECT 1 FROM pg_policy p WHERE (p.polrelid='public.matches'::regclass AND p.polname='Users can insert proposals') OR (p.polrelid='public.match_items'::regclass AND p.polname='Match participants can insert match_items'))"]
ORDS[146]=[exact_function_acl('conversation_page(text,integer,timestamptz,uuid)',AUTH),exact_function_acl('my_unread_count()',AUTH),
    idx('messages_preview_cursor_idx','messages',False,('conversation_id','created_at','id'),True),
    idx('messages_history_cursor_idx','messages',False,('conversation_id','created_at','id')),
    idx('messages_unread_idx','messages',False,('conversation_id','sender_id'),True),
    exact_indexdef('messages_preview_cursor_idx','messages',('conversation_id','created_at DESC','id DESC'),"deleted_at IS NULL AND message_type <> 'system'::text"),
    exact_indexdef('messages_history_cursor_idx','messages',('conversation_id','created_at DESC','id DESC')),
    exact_indexdef('messages_unread_idx','messages',('conversation_id','sender_id'),"read_at IS NULL AND deleted_at IS NULL")]
AIC='ai_consent_receipts';J='background_jobs'
# PostgreSQL 17.12 pretty deparse adds the OpExpr argument wrapper around
# the scalar SubLink's own parentheses; FigureColname supplies AS uid.
uid="user_id = ((SELECT auth.uid() AS uid))"
ORDS[147]=[exact_table_acl(AIC,dict(OWNER_ROLES,authenticated=('SELECT',))), exact_policy(AIC,'Users read their AI consent receipts','r',uid,None),
    exact_constraint(AIC,'ai_consent_receipts_pkey','PRIMARY KEY (user_id, purpose)'),
    exact_constraint(AIC,'ai_consent_receipts_user_id_fkey','FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE'),
    check_in(AIC,'ai_consent_receipts_purpose_check','purpose',('moderation','price'))]
ORDS[147]+=[exact_column(AIC,*c) for c in [('user_id','uuid',True,None),('purpose','text',True,None),('version','text',True,None),('granted_at','timestamptz',True,'now()')]]
ORDS[148]=[exact_table_acl(J,OWNER_ROLES),
    exact_policy(J,'Service manages background jobs','*','true','true',role='service_role'),
    exact_constraint(J,'background_jobs_pkey','PRIMARY KEY (id)'),
    exact_constraint(J,'background_jobs_dedupe_key_key','UNIQUE (dedupe_key)'),
    check_in(J,'background_jobs_kind_check','kind',('moderation',)),
    check_in(J,'background_jobs_status_check','status',('queued','running','done','failed')),
    idx('background_jobs_pending_idx',J,False,('available_at','created_at'),True),
    exact_index_predicate('background_jobs_pending_idx',any_expr('status',('queued','running'))),
    exact_function_acl('claim_background_jobs(integer)',OWN),exact_function_acl('finish_background_job(uuid,uuid,boolean,text)',OWN)]
# A single-element IN is deparsed into equality rather than ANY.
ORDS[148][4]=exact_constraint(J,'background_jobs_kind_check',"CHECK (kind = 'moderation'::text)")
ORDS[148]+=[exact_column(J,*c) for c in [('id','uuid',True,'gen_random_uuid()'),('kind','text',True,None),('dedupe_key','text',True,None),('payload','jsonb',True,None),('status','text',True,"'queued'::text"),('attempts','integer',True,'0'),('available_at','timestamptz',True,'now()'),('locked_until','timestamptz',False,None),('lock_token','uuid',False,None),('last_error','text',False,None),('created_at','timestamptz',True,'now()'),('finished_at','timestamptz',False,None)]]
ORDS[149]=[exact_column('messages','recipient_id','uuid',False,None),trigger('messages','set_message_recipient','set_message_recipient',23),
    exact_function_acl('set_message_recipient()',OWN),idx('messages_recipient_unread_idx','messages',False,('recipient_id',),True),
    exact_indexdef('messages_recipient_unread_idx','messages',('recipient_id',),"read_at IS NULL AND deleted_at IS NULL")]
ORDS[150]=[exact_function_acl('has_role(uuid,public.app_role)',FALL),exact_function_acl('is_staff(uuid)',FALL)]
ORDS[151]=[check_in(J,'background_jobs_kind_check','kind',('moderation','wishlist')),exact_function_acl('notify_on_wishlist_item()',OWN),
    exact_function_acl('process_wishlist_batch(uuid,timestamptz,uuid)',OWN),
    idx('wishlist_active_cursor_idx','wishlist_items',False,('id',),True),
    exact_index_predicate('wishlist_active_cursor_idx','is_active')]
def check_sql(i):
    if i not in ORDS:raise ValueError('unknown phase')
    tables=['auth.users','public.user_roles','public.items','public.profiles','public.matches','public.match_items','public.notifications','public.messages','public.wishlist_items','public.wishlist_item_matches','storage.objects']
    if i>=147:tables+=['public.ai_consent_receipts']
    if i>=148:tables+=['public.background_jobs']
    checks=no_rows(tables)+ORDS[i]
    return "SELECT ("+" AND\n".join(checks)+") IS TRUE;\n"
