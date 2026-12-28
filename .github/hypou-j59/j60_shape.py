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
ORDS = {
138:[],
139:["(SELECT count(*)=2 FROM pg_catalog.pg_class WHERE oid IN ('public.wishlist_items'::regclass,'public.wishlist_item_matches'::regclass) AND relrowsecurity)",
     "(SELECT count(*)=5 FROM pg_catalog.pg_policy WHERE polrelid IN ('public.wishlist_items'::regclass,'public.wishlist_item_matches'::regclass) AND polroles=ARRAY['authenticated'::regrole::oid])",
     idx('wishlist_items_active_lookup_idx','wishlist_items',False,('is_active','category'),True),
     trigger('wishlist_items','update_wishlist_items_updated_at','update_updated_at_column',19),
     trigger('items','notify_on_wishlist_item','notify_on_wishlist_item',5)],
140:["(SELECT pg_get_expr(d.adbin,d.adrelid,false) = $q$'pending_moderation'::text$q$ FROM pg_catalog.pg_attrdef d JOIN pg_catalog.pg_attribute a ON a.attrelid=d.adrelid AND a.attnum=d.adnum WHERE a.attrelid='public.items'::regclass AND a.attname='status' AND NOT a.attisdropped AND a.attnotnull AND a.atttypid='text'::regtype)",
    "(SELECT count(*)=4 FROM pg_catalog.pg_attribute WHERE attrelid='public.items'::regclass AND NOT attisdropped AND NOT attnotnull AND ((attname IN ('moderation_reason','moderation_reason_code','moderation_model') AND atttypid='text'::regtype) OR (attname='moderated_at' AND atttypid='timestamptz'::regtype)))",
    trigger('items','enforce_item_moderation_status','enforce_item_moderation_status',23),
    trigger('item_images','item_images_require_moderation','item_media_requires_moderation',21),trigger('item_videos','item_videos_require_moderation','item_media_requires_moderation',21)],
141:["(SELECT NOT attnotnull FROM pg_catalog.pg_attribute WHERE attrelid='public.matches'::regclass AND attname='item_a_id' AND NOT attisdropped)",
     "EXISTS (SELECT 1 FROM pg_catalog.pg_constraint WHERE conrelid='public.matches'::regclass AND conname='matches_cash_only_requires_amount' AND contype='c' AND convalidated)",
     idx('matches_one_open_cash_offer_per_buyer_item','matches',True,('user_a_id','item_b_id'),True)],
142:[trigger('items','close_matches_for_deleted_item','close_matches_for_deleted_item',17,('status',),True)],
143:["NOT EXISTS (SELECT 1 FROM pg_catalog.pg_constraint WHERE conrelid='public.matches'::regclass AND conname='matches_items_unique')",
     idx('matches_one_open_item_pair','matches',True,('item_a_id','item_b_id'),True),
     "NOT EXISTS (SELECT 1 FROM pg_catalog.pg_trigger WHERE tgrelid='public.items'::regclass AND tgname='notify_on_wishlist_item')",
     trigger('items','notify_on_wishlist_item_activated','notify_on_wishlist_item',17,('status',),True),
     trigger('item_images','item_images_require_moderation','item_media_requires_moderation',29),trigger('item_videos','item_videos_require_moderation','item_media_requires_moderation',29),
     trigger('item_images','validate_item_image_url','validate_item_media_url',23,('item_id','image_url')),trigger('item_videos','validate_item_video_url','validate_item_media_url',23,('item_id','video_url','thumbnail_url')),
     "NOT EXISTS (SELECT 1 FROM pg_catalog.pg_policy WHERE polrelid='storage.objects'::regclass AND polname IN ('Users can update item images','Users can delete item images','Users can update own item videos','Users can delete own item videos'))",
     "EXISTS (SELECT 1 FROM pg_catalog.pg_policy WHERE polrelid='public.item_videos'::regclass AND polname='Users can update own videos' AND polcmd='w' AND polroles=ARRAY['authenticated'::regrole::oid] AND polqual IS NOT NULL AND polwithcheck IS NOT NULL)"],
144:[trigger('item_videos','item_videos_require_moderation','item_media_requires_moderation',29,('item_id','video_url','thumbnail_url'))]
}
def check_sql(i):
    if i not in ORDS:raise ValueError('unknown phase')
    tables=['auth.users','public.user_roles','public.items','public.profiles','public.matches','public.match_items','public.notifications','storage.objects']
    if i>=139:tables+=['public.wishlist_items','public.wishlist_item_matches']
    checks=no_rows(tables)+ORDS[i]
    return "SELECT ("+" AND\n".join(checks)+") IS TRUE;\n"
def exact_function_acl(signature,grantees):
    # Explicit ACL rows only; owner, grantor, privilege and grant-option are all checked.
    f=lit('public.'+signature)+'::regprocedure'
    want='ARRAY['+','.join(map(lit,sorted(grantees)))+']::text[]'
    return ("EXISTS(SELECT 1 FROM pg_proc p WHERE p.oid="+f+
        " AND p.proowner='postgres'::regrole AND p.proacl IS NOT NULL "+
        "AND (SELECT array_agg(CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END ORDER BY (CASE WHEN a.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee)::text END) COLLATE \"C\") FROM aclexplode(p.proacl) a)="+want+
        " AND NOT EXISTS(SELECT 1 FROM aclexplode(p.proacl) a WHERE a.grantor<>'postgres'::regrole OR a.privilege_type<>'EXECUTE' OR a.is_grantable))")

def exact_table_acl(table):
    ref=lit('public.'+table)+'::regclass'
    privileges=['DELETE','INSERT','MAINTAIN','REFERENCES','SELECT','TRIGGER','TRUNCATE','UPDATE']
    want='ARRAY['+','.join(lit(r+':'+p) for r in ('anon','authenticated','postgres','service_role') for p in privileges)+']::text[]'
    return ("EXISTS(SELECT 1 FROM pg_class c WHERE c.oid="+ref+" AND c.relowner='postgres'::regrole AND c.relkind='r' AND c.relrowsecurity AND NOT c.relforcerowsecurity AND c.relreplident='d' AND c.relacl IS NOT NULL "+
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

def exact_policy(table,name,cmd,using,with_check,uv=(),cv=()):
    return ("EXISTS(SELECT 1 FROM pg_policy p WHERE p.polrelid="+lit('public.'+table)+"::regclass AND p.polname="+lit(name)+" AND p.polcmd="+lit(cmd)+" AND p.polpermissive AND p.polroles=ARRAY['authenticated'::regrole::oid] AND "+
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
def exact_trigger_when(table,name,expr):
    # Supported deparse of OLD/NEW; retain exact connective structure and literals.
    return ("EXISTS(SELECT 1 FROM pg_trigger g WHERE g.tgrelid="+lit('public.'+table)+"::regclass AND g.tgname="+lit(name)+
       " AND "+exact_expr("split_part(split_part(pg_get_triggerdef(g.oid,true),' WHEN (',2),') EXECUTE FUNCTION',1)",expr)+")")

FALL=('PUBLIC','anon','authenticated','postgres','service_role')
OWN=('postgres','service_role')
USER=('anon','authenticated','postgres','service_role')
AUTH=('authenticated','postgres','service_role')
EXTRA={i:[] for i in range(138,145)}
EXTRA[138]=[exact_function_acl('has_role(uuid,public.app_role)',FALL)]
EXTRA[139]=[exact_function_acl(f,OWN) for f in ('normalize_wishlist_text(text)','notify_on_wishlist_item()')]
EXTRA[139]+=[exact_table_acl(t) for t in ('wishlist_items','wishlist_item_matches')]
for name,cmd,u,c in [('view','r','auth.uid()=user_id',None),('insert','a',None,'auth.uid()=user_id'),('update','w','auth.uid()=user_id','auth.uid()=user_id'),('delete','d','auth.uid()=user_id',None)]:
    EXTRA[139].append(exact_policy('wishlist_items','Users can '+name+' own wishlist items',cmd,u,c))
wish="EXISTS (SELECT 1 FROM public.wishlist_items w WHERE w.id = wishlist_item_matches.wish_id AND w.user_id = auth.uid())"
EXTRA[139].append(exact_policy('wishlist_item_matches','Users can view own wishlist matches','r',wish,None,
    [wish.replace('WHERE w.id = wishlist_item_matches.wish_id AND w.user_id = auth.uid()', 'WHERE (w.id = wishlist_item_matches.wish_id) AND (w.user_id = auth.uid())')]))
for table,cols in (
 ('wishlist_items',[('id','uuid',True,'gen_random_uuid()'),('user_id','uuid',True,None),('name','text',True,None),('category','text',False,None),('brand_model','text',False,None),('details','text',False,None),('is_active','boolean',True,'true'),('created_at','timestamptz',True,'now()'),('updated_at','timestamptz',True,'now()')]),
 ('wishlist_item_matches',[('id','uuid',True,'gen_random_uuid()'),('wish_id','uuid',True,None),('item_id','uuid',True,None),('created_at','timestamptz',True,'now()')])):
    EXTRA[139]+=[exact_column(table,*col) for col in cols]
EXTRA[139]+=[exact_constraint('wishlist_items','wishlist_items_pkey','PRIMARY KEY (id)'),
    exact_constraint('wishlist_items','wishlist_items_name_check','CHECK (char_length(btrim(name)) >= 2 AND char_length(btrim(name)) <= 120)'),
    exact_constraint('wishlist_items','wishlist_items_user_id_fkey','FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE'),
    exact_constraint('wishlist_item_matches','wishlist_item_matches_pkey','PRIMARY KEY (id)'),
    exact_constraint('wishlist_item_matches','wishlist_item_matches_wish_id_fkey','FOREIGN KEY (wish_id) REFERENCES public.wishlist_items(id) ON DELETE CASCADE'),
    exact_constraint('wishlist_item_matches','wishlist_item_matches_item_id_fkey','FOREIGN KEY (item_id) REFERENCES public.items(id) ON DELETE CASCADE'),
    exact_constraint('wishlist_item_matches','wishlist_item_matches_wish_id_item_id_key','UNIQUE (wish_id, item_id)'),
    exact_index_predicate('wishlist_items_active_lookup_idx','is_active')]
EXTRA[140]=[exact_function_acl(f,USER) for f in ('enforce_item_moderation_status()','item_media_requires_moderation()')]+[exact_column('items',name,typ,False,None) for name,typ in [('moderation_reason','text'),('moderation_reason_code','text'),('moderation_model','text'),('moderated_at','timestamptz')]]+[exact_column('items','status','text',True,"'pending_moderation'::text")]
EXTRA[141]=[exact_function_acl('create_proposal(uuid[],uuid,integer)',AUTH),exact_function_acl('get_my_matches()',USER),exact_function_acl('cancel_match(uuid)',USER),
 exact_constraint('matches','matches_cash_only_requires_amount','CHECK (item_a_id IS NOT NULL OR cash_amount_cents > 0 AND NOT (cash_payer_user_id IS DISTINCT FROM user_a_id))',('CHECK (item_a_id IS NOT NULL OR cash_amount_cents > 0 AND NOT cash_payer_user_id IS DISTINCT FROM user_a_id)','CHECK (item_a_id IS NOT NULL OR (cash_amount_cents > 0 AND NOT (cash_payer_user_id IS DISTINCT FROM user_a_id)))')),
 exact_index_predicate('matches_one_open_cash_offer_per_buyer_item',"item_a_id IS NULL AND status = ANY (ARRAY['proposal'::text, 'accepted'::text])",("item_a_id IS NULL AND (status = ANY (ARRAY['proposal'::text, 'accepted'::text]))",))]
EXTRA[142]=[exact_function_acl('close_matches_for_deleted_item()',USER),exact_trigger_when('items','close_matches_for_deleted_item',"new.status='deleted'::text")]
video="user_id = auth.uid() AND (EXISTS (SELECT 1 FROM public.items WHERE items.id = item_videos.item_id AND items.user_id = auth.uid()))"
EXTRA[143]=[exact_trigger_when('items','notify_on_wishlist_item_activated',"old.status IS DISTINCT FROM 'active'::text AND new.status = 'active'::text"),exact_function_acl('create_proposal(uuid[],uuid,integer)',AUTH),exact_function_acl('enforce_matches_update_guard()',FALL),
 exact_function_acl('item_media_requires_moderation()',USER),exact_function_acl('validate_item_media_url()',OWN),
 exact_policy('item_videos','Users can update own videos','w',video,video,(video.replace('(EXISTS','EXISTS').replace('()))','())'),),(video.replace('(EXISTS','EXISTS').replace('()))','())'),)),
 exact_index_predicate('matches_one_open_item_pair',"item_a_id IS NOT NULL AND status = ANY (ARRAY['proposal'::text, 'accepted'::text])",("item_a_id IS NOT NULL AND (status = ANY (ARRAY['proposal'::text, 'accepted'::text]))",))]
EXTRA[144]=[exact_function_acl('validate_item_media_url()',OWN),exact_function_acl('replace_user_categories(uuid,text[])',AUTH)]
for i,checks in EXTRA.items():ORDS[i].extend(checks)
