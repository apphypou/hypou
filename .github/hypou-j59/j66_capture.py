"""J66 source-bound metadata-only SQL generation, no application routine calls."""
import j66_meta as m
import j61_shape as shape
import j63_meta as prior
import j64_meta as prior_meta
import j65_capture as prior_capture
ck=m.ck
L=shape.lit
def absence_functions(names):
    return "(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname IN ("+",".join(map(L,names))+"))=0"
# All noninternal enabled UPDATE triggers must target some other exact
# column list; source audit all 83 stock Storage migrations confirms no
# bucket UPDATE OF public or unrestricted app UPDATE trigger.
BUCKET_GATES=(
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND rolbypassrls AND NOT rolsuper)",
 "has_column_privilege('postgres','storage.buckets','id','SELECT') IS TRUE AND has_column_privilege('postgres','storage.buckets','public','UPDATE') IS TRUE AND has_column_privilege('postgres','storage.objects','bucket_id','SELECT') IS TRUE",
 "(SELECT count(*) FROM storage.buckets)=5 AND NOT EXISTS(SELECT 1 FROM storage.objects)",
 "NOT EXISTS(SELECT 1 FROM pg_trigger t JOIN pg_attribute a ON a.attrelid=t.tgrelid AND a.attname='public' AND NOT a.attisdropped WHERE t.tgrelid='storage.buckets'::regclass AND NOT t.tgisinternal AND t.tgenabled IN ('O','A') AND (t.tgtype::int & 16)=16 AND (cardinality(t.tgattr::smallint[])=0 OR a.attnum=ANY(t.tgattr::smallint[])))",
 "NOT EXISTS(SELECT 1 FROM pg_constraint c JOIN pg_attribute a ON a.attrelid='storage.buckets'::regclass AND a.attname='public' AND NOT a.attisdropped WHERE c.contype='f' AND ((c.conrelid=a.attrelid AND a.attnum=ANY(c.conkey)) OR (c.confrelid=a.attrelid AND a.attnum=ANY(c.confkey))))",
)
def index(name,table,cols,opts,types,classes,predicate=None,unique=False):
    ck(len(cols)==len(opts)==len(types)==len(classes))
    n=len(cols);rel=L("public."+name)
    cond=["i.indexrelid="+rel+"::regclass","i.indrelid="+L("public."+table)+"::regclass","am.amname='btree'",
        "i.indnkeyatts="+str(n),"i.indnatts="+str(n),"i.indisvalid","i.indisready","i.indislive","i.indimmediate",
        "i.indisunique="+str(unique).lower(),"i.indisprimary="+str(unique).lower(),"NOT i.indisexclusion","NOT i.indisreplident","i.indexprs IS NULL"]
    for j,(col,opt,t,c)in enumerate(zip(cols,opts,types,classes)):
        a="a"+str(j);o="o"+str(j)
        cond.append("EXISTS(SELECT 1 FROM pg_attribute "+a+" JOIN pg_opclass "+o+" ON "+o+".oid=i.indclass["+str(j)+"] JOIN pg_namespace ns ON ns.oid="+o+".opcnamespace WHERE "+a+".attrelid=i.indrelid AND "+a+".attnum=i.indkey["+str(j)+"] AND NOT "+a+".attisdropped AND "+a+".attname="+L(col)+" AND "+a+".atttypid="+L(t)+"::regtype AND i.indoption["+str(j)+"]="+str(opt)+" AND i.indcollation["+str(j)+"]="+a+".attcollation AND "+o+".opcname="+L(c)+" AND ns.nspname='pg_catalog' AND "+o+".opcmethod=am.oid AND "+o+".opcdefault AND "+o+".opcintype="+L(t)+"::regtype)")
    result=["EXISTS(SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_am am ON am.oid=c.relam WHERE "+" AND ".join(cond)+")",shape.idx(name,table,unique,cols,predicate is not None)]
    if predicate is not None:result.append(shape.exact_index_predicate(name,predicate))
    if not unique:result.append(shape.exact_indexdef(name,table,tuple(c+(" DESC"if opt==3 else "")for c,opt in zip(cols,opts)),predicate))
    return tuple(result)
def index_gate(stage):
    wanted=( (163,"wishlist_items_user_created_idx","wishlist_items",("user_id","created_at"),(0,3),("uuid","timestamptz"),("uuid_ops","timestamptz_ops"),None,False),
      (164,"items_active_coordinates_idx","items",("latitude","longitude","created_at"),(0,0,3),("float8","float8","timestamptz"),("float8_ops","float8_ops","timestamptz_ops"),"status = 'active'::text",False),
      (164,"items_active_owner_missing_coordinates_idx","items",("user_id","created_at"),(0,3),("uuid","timestamptz"),("uuid_ops","timestamptz_ops"),"status = 'active'::text AND latitude IS NULL",False),
      (164,"profiles_coordinates_idx","profiles",("latitude","longitude"),(0,0),("float8","float8"),("float8_ops","float8_ops"),None,False),
      (164,"trade_item_reservations_match_idx","trade_item_reservations",("match_id",),(0,),("uuid",),("uuid_ops",),None,False),
      (164,"trade_item_reservations_pkey","trade_item_reservations",("item_id",),(0,),("uuid",),("uuid_ops",),None,True))
    out=[]
    for onset,n,*args in wanted:
        if stage<onset:out.append("to_regclass("+L("public."+n)+") IS NULL")
        else:out.extend(index(n,*args))
    return tuple(out)
def function_shape(sig,names,inputs,ret,setret,lang,vol,defaults,outputs=()):
    obj=L("public."+sig)+"::regprocedure"
    it="ARRAY["+",".join(L(x)+"::regtype::oid"for x in inputs)+"]::oid[]"
    ns="ARRAY["+",".join(map(L,names))+"]::text[]"
    cond=["p.oid="+obj,"p.proowner='postgres'::regrole","p.prokind='f'","l.lanname="+L(lang),"p.prosecdef","NOT p.proisstrict","NOT p.proleakproof","p.proretset="+str(setret).lower(),"p.prorettype="+L(ret)+"::regtype","p.provolatile="+L(vol),"p.proparallel='u'","p.pronargs="+str(len(inputs)),"p.pronargdefaults="+str(defaults),"p.proargnames="+ns,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)="+it,"p.provariadic=0","p.prosupport=0","p.proconfig=ARRAY['search_path=public']::text[]","p.procost=100","p.prorows="+("1000"if setret else"0")]
    if outputs:
        allty="ARRAY["+",".join(L(x)+"::regtype::oid"for x in inputs+outputs)+"]::oid[]"
        modes="ARRAY["+",".join(L(x)for x in ("i",)*len(inputs)+("t",)*len(outputs))+"]::text[]"
        cond.extend(("p.proallargtypes="+allty,"ARRAY(SELECT x::text FROM unnest(p.proargmodes)x)="+modes))
    else:cond.extend(("p.proallargtypes IS NULL","p.proargmodes IS NULL"))
    if defaults==0:cond.append("p.proargdefaults IS NULL")
    return "EXISTS(SELECT 1 FROM pg_proc p JOIN pg_language l ON l.oid=p.prolang WHERE "+" AND ".join(cond)+")"
def rpc_effective(sig):
    obj=L("public."+sig)+"::regprocedure::oid"
    return (
      "NOT EXISTS(SELECT 1 FROM (VALUES ('public'::name),('anon'::name)) c(r) CROSS JOIN (VALUES ('EXECUTE'::text),('EXECUTE WITH GRANT OPTION'::text)) v(p) WHERE has_function_privilege(c.r,"+obj+",v.p) IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN (VALUES ('EXECUTE'::text),('EXECUTE WITH GRANT OPTION'::text)) v(p) WHERE c.rolname='anon' AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_function_privilege(r.oid,"+obj+",v.p) IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM (VALUES ('authenticated'::name),('service_role'::name)) c(r) WHERE has_function_privilege(c.r,"+obj+",'EXECUTE') IS DISTINCT FROM true OR has_function_privilege(c.r,"+obj+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname='authenticated' AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_function_privilege(r.oid,"+obj+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false)")
def function_gates(stage):
    out=[function_shape("is_staff(uuid)",("_user_id",),("uuid",),"boolean",False,"sql","s",0),
        function_shape("has_role(uuid,public.app_role)",("_user_id","_role"),("uuid","public.app_role"),"boolean",False,"sql","s",0),
        function_shape("is_match_participant(uuid)",("_match_id",),("uuid",),"boolean",False,"sql","s",0),
        function_shape("create_proposal(uuid[],uuid,integer)",("p_my_item_ids","p_their_item_id","p_cash_amount_cents"),("uuid[]","uuid","integer"),"uuid",False,"plpgsql","v",1),
        shape.exact_function_acl("create_proposal(uuid[],uuid,integer)",shape.AUTH)]
    out.extend(rpc_effective("create_proposal(uuid[],uuid,integer)"))
    if stage<163:out.append(absence_functions(("get_profile_wishlist",)))
    else:
        sig="get_profile_wishlist(uuid)"
        out.extend((function_shape(sig,("p_user_id","id","name","category","brand_model","details"),("uuid",),"record",True,"plpgsql","s",0,("uuid","text","text","text","text")),shape.exact_function_acl(sig,shape.AUTH)))
        out.extend(rpc_effective(sig))
    if stage<164:out.append(absence_functions(("reserve_trade_items","adaptive_feed")))
    else:
        sig="reserve_trade_items()"
        out.extend((function_shape(sig,(),(),"trigger",False,"plpgsql","v",0).replace("p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL").replace("ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector"),shape.exact_function_acl(sig,("anon","authenticated","postgres","service_role"))))
        sig="adaptive_feed(uuid,jsonb,integer,uuid[])"
        out.extend((function_shape(sig,("p_user_id","p_filters","p_limit","p_excluded"),("uuid","jsonb","integer","uuid[]"),"jsonb",False,"plpgsql","s",3),shape.exact_function_acl(sig,shape.AUTH)))
        out.extend(rpc_effective(sig))
    return tuple(out)
def reservations_rights():
    ref="'public.trade_item_reservations'::regclass"
    vals="(VALUES "+",".join("("+L(v)+"::text)"for v in shape.ALL_PRIVS)+")"
    return (
      shape.exact_table_acl("trade_item_reservations",dict(shape.OWNER_ROLES,authenticated=("SELECT",))),
      "NOT EXISTS(SELECT 1 FROM (VALUES ('public'::name),('anon'::name),('authenticated'::name)) r(n) CROSS JOIN "+vals+" p(v) WHERE has_table_privilege(r.n,"+ref+",p.v) IS DISTINCT FROM (r.n='authenticated' AND p.v='SELECT') OR has_table_privilege(r.n,"+ref+",p.v||' WITH GRANT OPTION') IS DISTINCT FROM false)",
      "NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN "+vals+" p(v) WHERE c.rolname IN ('anon','authenticated') AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND ((NOT(c.rolname='authenticated' AND p.v='SELECT') AND has_table_privilege(r.oid,"+ref+",p.v) IS DISTINCT FROM false) OR has_table_privilege(r.oid,"+ref+",p.v||' WITH GRANT OPTION') IS DISTINCT FROM false))",
      "NOT EXISTS(SELECT 1 FROM (VALUES ('postgres'::name),('service_role'::name)) r(n) CROSS JOIN "+vals+" p(v) WHERE has_table_privilege(r.n,"+ref+",p.v) IS DISTINCT FROM true)")
def reservation_gate(stage):
    common=[shape.exact_column("profiles","latitude","float8",False,None),shape.exact_column("profiles","longitude","float8",False,None)]
    if stage<164:
        return tuple(common+["to_regclass('public.trade_item_reservations') IS NULL","NOT EXISTS(SELECT 1 FROM pg_attribute WHERE attrelid='public.items'::regclass AND attname IN ('latitude','longitude') AND NOT attisdropped)","NOT EXISTS(SELECT 1 FROM pg_constraint WHERE conrelid='public.items'::regclass AND conname='items_valid_coordinates')","NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgrelid='public.matches'::regclass AND tgname='reserve_trade_items')"])
    tab="trade_item_reservations"
    common.extend((shape.exact_column("items","latitude","float8",False,None),shape.exact_column("items","longitude","float8",False,None),
       shape.exact_column(tab,"item_id","uuid",True,None),shape.exact_column(tab,"match_id","uuid",True,None),
       "(SELECT count(*) FROM pg_attribute WHERE attrelid='public.trade_item_reservations'::regclass AND attnum>0)=2",
       shape.exact_constraint(tab,"trade_item_reservations_pkey","PRIMARY KEY (item_id)"),
       shape.exact_constraint(tab,"trade_item_reservations_item_id_fkey","FOREIGN KEY (item_id) REFERENCES public.items(id)"),
       shape.exact_constraint(tab,"trade_item_reservations_match_id_fkey","FOREIGN KEY (match_id) REFERENCES public.matches(id) ON DELETE CASCADE"),
       "(SELECT count(*) FROM pg_constraint WHERE conrelid='public.trade_item_reservations'::regclass)=3",
       "(SELECT count(*) FROM pg_index WHERE indrelid='public.trade_item_reservations'::regclass)=2",
       "(SELECT count(*) FROM pg_policy WHERE polrelid='public.trade_item_reservations'::regclass)=1",
       shape.trigger("matches","reserve_trade_items","reserve_trade_items",19,("status",)),
       "NOT EXISTS(SELECT 1 FROM public.trade_item_reservations)"))
    return tuple(common)+reservations_rights()
def groups(stage):
    ck(type(stage)is int and stage in m.STAGES)
    return (("bucket_safety",BUCKET_GATES),("new_indexes",index_gate(stage)),("new_functions",function_gates(stage)),("reservations",reservation_gate(stage)),("events",(m.event_gate(stage),)))
