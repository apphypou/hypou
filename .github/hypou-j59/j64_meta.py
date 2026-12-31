"""J64 exact original156 and hosted-seed-omitted157 source admission and metadata."""
import hashlib,re,json,stat
import j61_shape as shape
import j63_meta as prior
import j64_ext as ext
ck=prior.ck
PINS={
156:("supabase/migrations/20260927131000_bound_feed_work.sql",3365,"2d804d16e78356a781943f4789fc3fc9b6a95ffa0a5b008825ce6e223bfa93d4","737ea8a7b78cf85da4df5b4be7cf78048fff6efa"),
157:("supabase/migrations/20260927132000_environment_media_origin.sql",3139,"7c98ec6978d31141f3a12aa887c01f3134b5e3f03c1757b79ae79b5949147cc7","efe8f7508328bffad39bcb87c33f693fe077e916")
}
D=prior.D
DERIVATIVE=(3015,"c1bbafe2294109c66430d33b3163a606280334392c0456516e5e9806df3615cf")
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i];ck(len(raw)==n and raw.endswith(b"\n") and D(raw)==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    if i==156:return raw
    lines=raw.splitlines(keepends=True);omitted=lines[5]
    ck(len(omitted)==124 and D(omitted)=="42020a3c629db771b7ac588340ee3c25a091bfdd3052b9cdfd06db9f2569bd0e")
    result=b"".join(lines[:5]+lines[6:]);ck((len(result),D(result))==DERIVATIVE)
    ck(b"https://"not in result and b"INSERT INTO public.runtime_settings"not in result and D(prior.body(result))=="4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15")
    return result
def read_source(root,i):
    p,n,_,_=PINS[i];f=root/p
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==n)
    return admit(i,f.read_bytes())
pub=prior.pub
fn=prior.fn
REC=fn("recommended_items","uuid,integer")
PAGE=fn("conversation_page","text,integer,timestamp with time zone,uuid")
COUNT=fn("my_unread_count","")
MEDIA=fn("validate_item_media_url","")
SETTINGS="runtime_settings"
NEW156={pub("index","items",n)for n in ("items_name_search_idx","items_description_search_idx","items_active_category_price_idx")}
CH156={REC,PAGE,COUNT}
NEW157={pub("relation",SETTINGS),pub("column",SETTINGS,"name"),pub("column",SETTINGS,"value"),
 pub("constraint",SETTINGS,"runtime_settings_pkey"),pub("index",SETTINGS,"runtime_settings_pkey"),pub("policy",SETTINGS,"Service manages runtime settings")}
CH157={MEDIA}
def delta(i,b,a):
    ck(i in (156,157) and type(b)is dict and type(a)is dict)
    added,changed=(NEW156,CH156)if i==156 else(NEW157,CH157)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(b)&set(a)if b[k]!=a[k]})==(added,set(),changed))
    return True

# Capture exact identities/bodies/metadata. Strip solely the source-changed
# field and location-bearing default expression (exact canonical expression
# separately captured). All other pg_proc fields remain byte-identical.
TARGETS=(
 ("recommended_items","uuid,integer","fb3a97b46c9499bb185f55452f74adecc38ea62022afde808e1d1f2abe5d6f71","f9c9208ce1319cfabd4c26ce460c8a0b214fcab7ca6d6fe47c1b8c989ceb7ed6"),
 ("conversation_page","text,integer,timestamptz,uuid","6f1d86adb13e0ba9fa22ee860c5cff649370dd23bd99f4f64b177dffd7e620ae","6f1d86adb13e0ba9fa22ee860c5cff649370dd23bd99f4f64b177dffd7e620ae"),
 ("my_unread_count","","2267196e106c003a8a00ad9ae826fc992ffcc5a7b9d88b9b73db0c324ba3d1c3","2267196e106c003a8a00ad9ae826fc992ffcc5a7b9d88b9b73db0c324ba3d1c3"),
 ("validate_item_media_url","","d5ee36a06b0ee4d1683c070d371a711e5ca36029ed585e098d5ebf2c0f9aacae","4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15")
)
TARGET_SQL=("WITH wanted(i,sig) AS (VALUES "+",".join("("+str(i)+","+shape.lit("public."+n+"("+a+")")+")"for i,(n,a,*_)in enumerate(TARGETS))+"), rows AS ("+
 "SELECT w.i,p.oid::bigint,p.prosecdef,encode(sha256(convert_to(p.prosrc,'UTF8')),'hex') body,"+
 "encode(sha256(convert_to((to_jsonb(p)-'oid'-'prosecdef'-'prosrc'-'proargdefaults')::text,'UTF8')),'hex') other,"+
 "pg_get_expr(p.proargdefaults,0,true) defaults FROM wanted w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "+
 "SELECT json_agg(json_build_array(i,oid,prosecdef,body,other,defaults) ORDER BY i)::text FROM rows;\n").encode()
TARGET_CAP=4096
TARGET_ROW_HOLDS=("shape","order","oid","flag","digest_body","digest_other","body","defaults")
TARGET_HOLDS=("frame","json","rows","duplicate_oid")+tuple("row%d_"%i+v for i in range(4) for v in TARGET_ROW_HOLDS)
class TargetHold(ValueError):
    def __init__(self,category):
        ck(category in TARGET_HOLDS)
        self.category=category
        super().__init__("J64 target HOLD")
def target_ck(v,category):
    if not v:raise TargetHold(category)
def parse_targets(raw,completed):
    target_ck(completed in (155,156,157)and type(raw)is bytes and 1<len(raw)<TARGET_CAP and raw.endswith(b"\n") and raw.count(b"\n")==1,"frame")
    try:rows=json.loads(raw)
    except (ValueError,UnicodeError):raise TargetHold("json")from None
    target_ck(type(rows)is list and len(rows)==4,"rows")
    out=[]
    for i,row in enumerate(rows):
        k="row%d_"%i
        target_ck(type(row)is list and len(row)==6,k+"shape")
        target_ck(type(row[0])is int and row[0]==i,k+"order")
        target_ck(prior.oid(row[1]),k+"oid")
        target_ck(type(row[2])is bool,k+"flag")
        target_ck(prior.digest(row[3]),k+"digest_body")
        target_ck(prior.digest(row[4]),k+"digest_other")
        flag=True if i in (0,3)or completed>=156 else False
        expected=TARGETS[i][3] if (i==0 and completed>=156)or(i==3 and completed>=157)else TARGETS[i][2]
        target_ck(row[2] is flag,k+"flag")
        target_ck(row[3]==expected,k+"body")
        # Exact prior values, canonical readback. No default normalization.
        defaults=("50","'main'::text, 30, NULL::timestamp with time zone, NULL::uuid",None,None)
        target_ck(row[5]==defaults[i],k+"defaults")
        out.append(tuple(row))
    target_ck(len({r[1]for r in out})==4,"duplicate_oid")
    return tuple(out)
def target_delta(b,a):
    ck(len(b)==len(a)==4 and all((x[0],x[1],x[4],x[5])==(y[0],y[1],y[4],y[5])for x,y in zip(b,a)))
    return True
def index_pre():
    return " AND ".join("to_regclass("+shape.lit("public."+n)+") IS NULL"for n in ("items_name_search_idx","items_description_search_idx","items_active_category_price_idx","conversations_match_id_idx"))
def indexes():
    # Exact GIN opclass member and physical key binding in addition to
    # canonical index predicates; no protected row evaluation.
    checks=[shape.idx("conversations_match_id_key","conversations",True,("match_id",)),
        shape.idx("conversations_match_id_unique","conversations",True,("match_id",)),
        "to_regclass('public.conversations_match_id_idx') IS NULL"]
    for name,col in (("items_name_search_idx","name"),("items_description_search_idx","description")):
        checks.extend((shape.idx(name,"items",False,(col,),True),
          shape.exact_index_predicate(name,"status = 'active'::text"),
          "EXISTS(SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_am m ON m.oid=c.relam JOIN pg_attribute a ON a.attrelid=i.indrelid AND a.attname="+shape.lit(col)+
           " WHERE i.indexrelid="+shape.lit("public."+name)+"::regclass AND i.indrelid='public.items'::regclass AND m.amname='gin' AND i.indclass[0]="+ext.cls("gin")+
           " AND i.indkey[0]=a.attnum AND NOT a.attisdropped AND i.indnkeyatts=1 AND i.indnatts=1 AND i.indisvalid AND i.indisready AND i.indislive AND NOT i.indisunique AND NOT i.indisprimary AND indexprs IS NULL)"))
    checks.extend((shape.idx("items_active_category_price_idx","items",False,("category","market_value","id"),True),
      shape.exact_index_predicate("items_active_category_price_idx","status = 'active'::text"),
      shape.exact_indexdef("items_active_category_price_idx","items",("category","market_value","id"),"status = 'active'::text")))
    return tuple(checks)
def effective_settings(columns=False):
    sql=prior.effective("push_delivery_receipts",False,columns)
    ck("'public.push_delivery_receipts'" in sql and "runtime_settings"not in sql)
    return sql.replace("'public.push_delivery_receipts'","'public.runtime_settings'")
def settings_shape():
    return (shape.exact_table_acl(SETTINGS,shape.OWNER_ROLES),
     shape.exact_column(SETTINGS,"name","text",True,None),shape.exact_column(SETTINGS,"value","text",True,None),
     "(SELECT array_agg(attname::text ORDER BY attnum)FROM pg_attribute WHERE attrelid='public.runtime_settings'::regclass AND attnum>0 AND NOT attisdropped)=ARRAY['name','value']::text[]",
     "(SELECT count(*) FROM pg_attribute WHERE attrelid='public.runtime_settings'::regclass AND attnum>0)=2",
     shape.exact_constraint(SETTINGS,"runtime_settings_pkey","PRIMARY KEY (name)"),
     shape.idx("runtime_settings_pkey",SETTINGS,True,("name",)),
     "(SELECT count(*) FROM pg_constraint WHERE conrelid='public.runtime_settings'::regclass)=1",
     "(SELECT count(*) FROM pg_index WHERE indrelid='public.runtime_settings'::regclass)=1",
     "EXISTS(SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_am a ON a.oid=c.relam WHERE i.indrelid='public.runtime_settings'::regclass AND i.indisprimary AND i.indisunique AND i.indislive AND i.indimmediate AND NOT i.indnullsnotdistinct AND i.indnkeyatts=1 AND i.indnatts=1 AND a.amname='btree' AND i.indpred IS NULL AND i.indexprs IS NULL)",
     shape.exact_policy(SETTINGS,"Service manages runtime settings","*","true","true",role="service_role"),
     "(SELECT count(*) FROM pg_policy WHERE polrelid='public.runtime_settings'::regclass)=1",
     "NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgrelid='public.runtime_settings'::regclass AND NOT tgisinternal)",
     "NOT EXISTS(SELECT 1 FROM pg_publication_rel WHERE prrelid='public.runtime_settings'::regclass)",
     "NOT EXISTS(SELECT 1 FROM public.runtime_settings)",effective_settings(),effective_settings(True))
def target_shape():
    # Exact prior authenticated RPC grant set, validator remains service-only.
    # Prior public function metadata and before/after exact hashes bind all
    # signature/return/argument/security settings, not a client execution.
    checks=[shape.exact_function_acl("recommended_items(uuid,integer)",shape.AUTH),
      shape.exact_function_acl("conversation_page(text,integer,timestamptz,uuid)",shape.AUTH),shape.exact_function_acl("my_unread_count()",shape.AUTH),
      shape.exact_function_acl("validate_item_media_url()",shape.OWN)]
    # PUBLIC/anon denied direct and all reachable SET roles; authenticated
    # and service must execute, no grant options or elevated role paths.
    for sig in ("recommended_items(uuid,integer)","conversation_page(text,integer,timestamptz,uuid)","my_unread_count()"):
        obj=shape.lit("public."+sig)+"::regprocedure::oid"
        checks.append("NOT EXISTS(SELECT 1 FROM (VALUES ('public'::name),('anon'::name)) c(r) CROSS JOIN (VALUES ('EXECUTE'::text),('EXECUTE WITH GRANT OPTION'::text)) v(p) WHERE has_function_privilege(c.r,"+obj+",v.p) IS DISTINCT FROM false)")
        checks.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r CROSS JOIN (VALUES ('EXECUTE'::text),('EXECUTE WITH GRANT OPTION'::text)) v(p) WHERE c.rolname='anon' AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_function_privilege(r.oid,"+obj+",v.p) IS DISTINCT FROM false)")
        checks.append("NOT EXISTS(SELECT 1 FROM (VALUES ('authenticated'::name),('service_role'::name)) c(r) WHERE has_function_privilege(c.r,"+obj+",'EXECUTE') IS DISTINCT FROM true OR has_function_privilege(c.r,"+obj+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false)")
        checks.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname='authenticated' AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND has_function_privilege(r.oid,"+obj+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false)")
    # Exact scoped validator EXECUTE deny, reuse same fixed prior expression
    # with only exact target regprocedure literal substitution.
    sql=prior.effective("notify_push(uuid,text,text,jsonb)",True)
    ck("'public.notify_push(uuid,text,text,jsonb)'"in sql)
    checks.append(sql.replace("'public.notify_push(uuid,text,text,jsonb)'","'public.validate_item_media_url()'"))
    return tuple(checks)
def groups(completed):
    ck(completed in (155,156,157))
    return (("targets",target_shape()),
      ("indexes",(index_pre(),shape.idx("conversations_match_id_key","conversations",True,("match_id",)),shape.idx("conversations_match_id_unique","conversations",True,("match_id",)))if completed==155 else indexes()),
      ("settings",("to_regclass('public.runtime_settings') IS NULL",)if completed<157 else settings_shape()))
