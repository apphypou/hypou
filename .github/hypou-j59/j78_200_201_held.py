"""Held J78 #200–201 strict source/admission/metadata adapter.
No SQL execution, client data, function calls, external provider, or production.
Requires actual raw199 predecessor and independent preserved full J77/inherited
catalog closure; never use this isolated adapter as whole-schema admission.
"""
import hashlib,json,re
from dataclasses import dataclass
import j77_typed_held as m
import j77_pg_metadata_held as ph
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j75_routines as prev
ck=m.ck
PIN=[[200,"supabase/migrations/20261107214000_chat_text_send_idempotency.sql",3630,"306b94715e90dca531f2234ec49cb9d6194fd9a14ffa1d108b36f4a6053d0f05","2996478627c90cc2b27514c13390b6ced467c17e",3615,"1245620d039ab8f27ee625532e38ab5664382347ddb901e12dec9bf2b8377ace","fbbbed633a827554822afe6e08bf692acf92eb02",2854,"61c6e65fa7525128edfdb74ff780dc6e810f6cbc379e3e051a63d2f5ffd5b063","988ffaf4b4b4a6a1844fa4e4a5efb9bb47e5fd44"],[201,"supabase/migrations/20261107221000_preserve_referenced_avatar_during_cleanup.sql",858,"64675701b777239f407b7cad5b48b7aa43f059d5850d7a47eadc509350f48954","d52e580fc0d117374a6cba3fc07e84194b5a5b2b",843,"b7a8fde093d7926a8e85b996a2c812be1f25ce9427749835740ac7e39f937198","f95d4b6c6387f5c92aa0718d15896528c1568907",502,"af5386eb2b18796f118b8f36d3c0c0c4aff6aca51f4f017aa871cdbc34208b21","e301992470ed3d90daf79009192983c516e5831e"]]
OLD_SEND_BYTES=2203;OLD_SEND_SHA="9c379f7a49ff71042a6ef1d9dff183ed45b19cb72ae3599b8683121b49905272"
OLD_MEDIA_BYTES=484;OLD_MEDIA_SHA="06bbdc310bd0c51bb9d19d0ff287ee27f74f1cf13c5e6bbb87c4d8157d009c8b"
STAGES=(199,200,201)
ORDINALS=(200,201)
OLD_SEND="public.send_message(uuid,text,text,text)"
NEW_SEND="public.send_message(uuid,text,text,text,uuid)"
MEDIA="public.media_is_referenced(text,text)"
NEW_INDEX="messages_sender_request_idx"
MESSAGE_ACL=m.grants(("postgres","service_role"),m.ALL)+m.grants(("anon","authenticated"),tuple(x for x in m.ALL if x not in("INSERT","UPDATE")))
MESSAGE_ACL=tuple(sorted(MESSAGE_ACL))
SEND_ACL=m.AUTH
MEDIA_ACL=m.grants(("postgres","service_role"),("EXECUTE",))
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def pin(i):
    ck(type(i)is int and i in ORDINALS)
    return PIN[i-200]
def admit(i,data):
    q=pin(i)
    ck(type(data)is bytes and len(data)==q[2] and hashlib.sha256(data).hexdigest()==q[3] and hashlib.sha1(b"blob "+str(len(data)).encode()+b"\0"+data).hexdigest()==q[4])
    ck(data.startswith(b"BEGIN;\n") and data.endswith(b"COMMIT;\n"))
    v=data[7:-8]
    ck(len(v)==q[5] and hashlib.sha256(v).hexdigest()==q[6] and hashlib.sha1(b"blob "+str(len(v)).encode()+b"\0"+v).hexdigest()==q[7])
    tag=b"$function$"if i==200 else b"$$";a=v.split(tag)
    ck(len(a)==3 and len(a[1])==q[8] and hashlib.sha256(a[1]).hexdigest()==q[9] and hashlib.sha1(b"blob "+str(len(a[1])).encode()+b"\0"+a[1]).hexdigest()==q[10])
    return v
def sql(s):return ph.enc(s)
def table_sql():
    return sql("WITH t AS (SELECT * FROM pg_class WHERE oid='public.messages'::regclass) SELECT json_build_array("
      "json_build_array(t.oid::bigint,t.reltype::bigint,t.relowner::bigint,t.relnatts,t.relkind::text,t.relrowsecurity,t.relforcerowsecurity,t.relacl IS NULL,"+ph.acl_sql("t.relacl")+","+ph.digest_sql("to_jsonb(t)-'relnatts'")+"),"
      "(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attnotnull,a.atthasdef,a.atthasmissing,a.attidentity::text,a.attgenerated::text,a.attisdropped,a.attislocal,a.attinhcount,a.attstattarget,a.attndims,a.attacl IS NULL,"+ph.acl_sql("a.attacl")+",a.attoptions IS NULL,a.attfdwoptions IS NULL,a.attmissingval IS NULL,"+ph.digest_sql("to_jsonb(a)")+",a.attoptions) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=t.oid AND a.attnum>0),"
      "(SELECT json_agg(json_build_array(c.relname::text,c.oid::bigint,"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(i)")+") ORDER BY c.relname::text COLLATE \"C\") FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid WHERE i.indrelid=t.oid),"
      "(SELECT count(*) FROM public.messages))::text FROM t")
def stock_sql():
    return sql("SELECT json_build_array("
      "'public'::regnamespace::oid::bigint,'postgres'::regrole::oid::bigint,(SELECT oid::bigint FROM pg_language WHERE lanname='plpgsql'),"
      "(SELECT oid::bigint FROM pg_language WHERE lanname='sql'),"
      "(SELECT json_build_array(o.oid::bigint,o.opcname::text,o.opcintype::bigint,o.opcdefault,o.opckeytype::bigint,a.oid::bigint,a.amname::text) FROM pg_opclass o JOIN pg_am a ON a.oid=o.opcmethod JOIN pg_namespace n ON n.oid=o.opcnamespace WHERE n.nspname='pg_catalog' AND a.amname='btree' AND o.opcname='uuid_ops'),"
      "(SELECT json_build_array(oid::bigint,typname::text,typlen,typbyval,typalign::text,typstorage::text,typcollation::bigint) FROM pg_type WHERE oid=2950),"
      "(SELECT json_agg(json_build_array(rolname::text,oid::bigint) ORDER BY rolname::text COLLATE \"C\") FROM pg_roles WHERE rolname IN('anon','authenticated','postgres','service_role')))::text")
@dataclass(frozen=True)
class Stock:
    namespace:int;owner:int;plpgsql:int;langsql:int;uuidclass:int;roles:tuple
def parse_stock(b):
    x=ph.frame(b,16384);ck(type(x)is list and len(x)==7 and all(m.oid(v)for v in x[:4])and x[0]==2200 and x[2]>=12000 and x[3]==14)
    a=x[4];ck(type(a)is list and len(a)==7 and m.oid(a[0])and a[0]<12000 and ph.equal(a[1:],["uuid_ops",2950,True,0,403,"btree"]))
    ck(ph.equal(x[5],[2950,"uuid",16,False,"c","p",0]))
    r=x[6];ck(type(r)is list and len(r)==4 and tuple(v[0]for v in r)==("anon","authenticated","postgres","service_role")and all(type(v)is list and len(v)==2 and m.oid(v[1])for v in r)and len({v[1]for v in r})==4 and dict(r)["postgres"]==x[1])
    return Stock(*x[:4],a[0],ph.freeze(r))
@dataclass(frozen=True)
class Table:
    header:tuple;columns:tuple;indexes:tuple
def attribute_version(options,exact):
    # PostgreSQL REL_17_12 reserves pg_attver and assigns positive WAL LSNs.
    # Existing options remain in every byte-identical row fingerprint; the
    # newly added attribute must have only the internally created version.
    ck(type(exact)is bool and type(options)is list and 1<=len(options)<=16 and all(type(v)is str and 1<=len(v)<=256 for v in options) and len(set(options))==len(options))
    versions=[v[10:]for v in options if v.startswith("pg_attver=")]
    ck(len(versions)==1 and (not exact or len(options)==1))
    v=versions[0];ck(re.fullmatch(r"[1-9][0-9]{0,19}",v)is not None)
    n=int(v);ck(0<n<=18446744073709551615)
    return n
def parse_table(b,stage,st,table_oid,type_oid):
    stage_ok(stage);ck(type(st)is Stock and m.oid(table_oid)and m.oid(type_oid))
    x=ph.frame(b,131072);ck(type(x)is list and len(x)==4 and type(x[3])is int and x[3]==0)
    t=x[0];ck(type(t)is list and len(t)==10 and ph.equal(t[:3],[table_oid,type_oid,st.owner])and type(t[3])is int and 5<=t[3]<=128 and ph.equal(t[4:8],["r",True,False,False])and ph.acl(t[8],"t")==MESSAGE_ACL and m.sha(t[9]))
    a=x[1];ck(type(a)is list and len(a)==t[3]);versions=[]
    for i,q in enumerate(a,1):
        ck(type(q)is list and len(q)==27 and type(q[0])is int and q[0]==i and type(q[1])is str and 1<=len(q[1])<=128 and type(q[2])is int and 0<=q[2]<=4294967295 and type(q[3])is int and type(q[4])is int and type(q[5])is int)
        ck(all(type(q[j])is bool for j in (6,10,11,12,15,16,20,22,23,24)) and all(type(q[j])is str for j in (7,8,9,13,14)) and type(q[17])is int and (q[18] is None or type(q[18])is int)and type(q[19])is int and m.sha(q[25]))
        rights=ph.acl(q[21],"t");ck(q[20] is (not rights))
        ck(q[22]is False);versions.append(attribute_version(q[26],stage>=200 and i==len(a)))
    ck(versions==sorted(versions))
    names=[q[1]for q in a];ck(len(set(names))==len(names) and all(n in names for n in ("id","conversation_id","sender_id","content")))
    for n in ("conversation_id","sender_id"):
        q=a[names.index(n)];ck(q[2]==2950 and q[15]is False)
    if stage==199:ck("request_id"not in names)
    else:
        ck(names[-1]=="request_id")
        ck(ph.equal(a[-1][1:25],["request_id",2950,-1,0,16,False,"c","p","",False,False,False,"","",False,True,0,None,0,True,[],False,True,True]))
        ck(len(versions)>1 and versions[-1]>max(versions[:-1]))
    z=x[2];ck(type(z)is list and 1<=len(z)<=128 and all(type(v)is list and len(v)==4 and type(v[0])is str and 1<=len(v[0])<=128 and m.oid(v[1])and m.sha(v[2])and m.sha(v[3])for v in z))
    ck(len({v[0]for v in z})==len(z)and len({v[1]for v in z})==len(z)and z==sorted(z,key=lambda v:v[0]))
    ck((NEW_INDEX in {v[0]for v in z})is(stage>=200))
    return Table(ph.freeze(t),ph.freeze(a),ph.freeze(z))
def index_sql(stage):
    stage_ok(stage)
    return sql("SELECT json_build_array((SELECT json_build_array(c.oid::bigint,c.relname::text,c.relnamespace::bigint,c.relowner::bigint,c.relkind::text,c.relam::bigint,c.reloptions,c.relnatts,c.reltype::bigint,c.reltablespace::bigint,c.relacl IS NULL,c.relrowsecurity,c.relforcerowsecurity,c.relispartition,i.indrelid::bigint,i.indnatts,i.indnkeyatts,i.indisunique,i.indnullsnotdistinct,i.indisprimary,i.indisexclusion,i.indimmediate,i.indisclustered,i.indisvalid,i.indcheckxmin,i.indisready,i.indislive,i.indisreplident,i.indkey::smallint[],i.indcollation::oid[]::bigint[],i.indclass::oid[]::bigint[],i.indoption::smallint[],i.indexprs::text,i.indpred::text,pg_get_expr(i.indpred,i.indrelid,false),pg_get_indexdef(c.oid),"+ph.digest_sql("to_jsonb(c)")+","+ph.digest_sql("to_jsonb(i)")+") FROM pg_class c JOIN pg_index i ON i.indexrelid=c.oid WHERE c.oid=to_regclass('public.messages_sender_request_idx')),"
      "(SELECT COALESCE(json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attisdropped,a.attacl IS NULL,"+ph.digest_sql("to_jsonb(a)")+") ORDER BY a.attnum),'[]'::json) FROM pg_attribute a WHERE a.attrelid=to_regclass('public.messages_sender_request_idx') AND a.attnum>0),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d WHERE d.classid=1259 AND d.objid=to_regclass('public.messages_sender_request_idx')),"
      "(SELECT count(*) FROM pg_constraint WHERE conindid=to_regclass('public.messages_sender_request_idx')),(SELECT count(*) FROM pg_shdepend WHERE classid=1259 AND objid=to_regclass('public.messages_sender_request_idx') AND dbid=(SELECT oid FROM pg_database WHERE datname=current_database())),"
      "(SELECT count(*) FROM pg_depend WHERE refclassid=1259 AND refobjid=to_regclass('public.messages_sender_request_idx')),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN pg_attribute a ON a.attrelid='public.messages'::regclass AND a.attname='request_id' WHERE d.classid=1259 AND d.objid=a.attrelid AND d.objsubid=a.attnum),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN pg_attribute a ON a.attrelid='public.messages'::regclass AND a.attname='request_id' WHERE d.refclassid=1259 AND d.refobjid=a.attrelid AND d.refobjsubid=a.attnum),"
      "(SELECT count(*) FROM pg_shdepend d JOIN pg_attribute a ON a.attrelid='public.messages'::regclass AND a.attname='request_id' WHERE d.classid=1259 AND d.objid=a.attrelid AND d.objsubid=a.attnum AND d.dbid=(SELECT oid FROM pg_database WHERE datname=current_database())))::text")
def nulltest(rawtext,attnum):
    ck(type(rawtext)is str and 0<len(rawtext)<=4096)
    # PG17.12 index.c stores make_ands_explicit(ii_Predicate), not a list.
    # Exactly one predicate means the actual root is a NULLTEST Node.
    v=p.parse_node(rawtext)
    d=raw.start_fields(v,"NULLTEST","arg nulltesttype argisrow location")
    ck({k:v for k,v in d.items()if k!="arg"}=={"nulltesttype":"1","argisrow":"false","location":"@source-offset"})
    evo.var(d["arg"],1,evo.Col(attnum,"request_id",2950,"uuid",-1,0))
def parse_index(b,stage,st,t):
    stage_ok(stage);ck(type(st)is Stock and type(t)is Table)
    x=ph.frame(b,65536);ck(type(x)is list and len(x)==9 and ph.equal(x[3:7],[0,0,0,[]])and type(x[8])is int and x[8]==0)
    if stage==199:ck(ph.equal(x[:3],[None,[],[]])and x[7]==[]);return None
    q=x[0];ck(type(q)is list and len(q)==38 and m.oid(q[0]))
    d={r[0]:r for r in t.indexes};ck(q[0]==d[NEW_INDEX][1]and ph.equal(q[1:14],[NEW_INDEX,st.namespace,st.owner,"i",403,None,3,0,0,True,False,False,False])and q[14]==t.header[0])
    ck(ph.equal(q[15:28],[3,3,True,False,False,False,True,False,True,False,True,True,False]))
    names=("conversation_id","sender_id","request_id");a={r[1]:r[0]for r in t.columns};ids=[a[n]for n in names]
    ck(ph.equal(q[28:33],[ids,[0,0,0],[st.uuidclass]*3,[0,0,0],None]))
    nulltest(q[33],ids[-1]);ck(q[34]=="(request_id IS NOT NULL)" and q[35]=="CREATE UNIQUE INDEX messages_sender_request_idx ON public.messages USING btree (conversation_id, sender_id, request_id) WHERE (request_id IS NOT NULL)" and tuple(q[36:])==d[NEW_INDEX][2:])
    z=x[1];ck(type(z)is list and len(z)==3)
    for i,r in enumerate(z,1):ck(type(r)is list and len(r)==12 and ph.equal(r[:11],[i,names[i-1],2950,-1,0,16,False,"c","p",False,True])and m.sha(r[11]))
    # PG17 index.c independently inserts simple key auto dependencies and
    # predicate auto dependencies. pg_depend.c explicitly preserves duplicates.
    # All UUID btree opclass/type references are pinned. No FK/constraint/owner.
    want=sorted([[1259,q[0],0,1259,t.header[0],a,"a"]for a in ids+[ids[-1]]])
    ck(ph.equal(x[2],want)and ph.equal(x[7],[r for r in want if r[5]==ids[-1]]))
    return ph.freeze(x)
def fn_sql(stage):
    stage_ok(stage);ref=OLD_SEND if stage==199 else NEW_SEND
    wanted="(0,"+ph.lit(ref)+"),(1,"+ph.lit(MEDIA)+")"
    return sql("WITH w(i,sig) AS (VALUES "+wanted+"), f AS (SELECT w.i,p.* FROM w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT json_build_array("
      "(SELECT json_agg(json_build_array(f.i,f.oid::bigint,f.pronamespace::bigint,f.proowner::bigint,f.proname::text,f.prorettype::bigint,f.proargtypes::oid[]::bigint[],f.proargnames,f.pronargs,f.pronargdefaults,f.proallargtypes IS NULL,f.proargmodes IS NULL,f.proretset,f.prolang::bigint,f.provolatile::text,f.prosecdef,f.proconfig,f.prokind::text,f.proparallel::text,f.proisstrict,f.proleakproof,f.procost::text,f.prorows::text,f.provariadic::bigint,f.prosupport::oid::bigint,f.protrftypes IS NULL,f.probin IS NULL,f.prosqlbody IS NULL,octet_length(convert_to(f.prosrc,'UTF8')),"+ph.digest_sql("f.prosrc")+",f.proargdefaults::text,pg_get_expr(f.proargdefaults,0,true),f.proacl IS NULL,"+ph.acl_sql("f.proacl")+","+ph.digest_sql("to_jsonb(f)-'i'-'prosrc'")+") ORDER BY f.i) FROM f),"
      "(SELECT count(*) FROM pg_proc WHERE pronamespace='public'::regnamespace AND proname='send_message'),"
      "(SELECT count(*) FROM pg_proc WHERE pronamespace='public'::regnamespace AND proname='media_is_referenced'),to_regprocedure("+ph.lit(NEW_SEND if stage==199 else OLD_SEND)+") IS NULL,"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN f ON d.classid=1255 AND d.objid=f.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.refobjsubid,d.deptype::text) ORDER BY d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.refobjsubid,d.deptype),'[]'::json) FROM pg_depend d JOIN f ON d.refclassid=1255 AND d.refobjid=f.oid),"
      "(SELECT COALESCE(json_agg(json_build_array(d.dbid::bigint,d.classid::bigint,d.objid::bigint,d.objsubid,d.refclassid::bigint,d.refobjid::bigint,d.deptype::text) ORDER BY d.dbid,d.classid,d.objid,d.objsubid,d.refclassid,d.refobjid,d.deptype),'[]'::json) FROM pg_shdepend d JOIN f ON d.classid=1255 AND d.objid=f.oid WHERE d.dbid=(SELECT oid FROM pg_database WHERE datname=current_database())),(SELECT oid::bigint FROM pg_database WHERE datname=current_database()))::text")
def defaults(rawtext,deparse,stage):
    ck(type(rawtext)is str and 0<len(rawtext)<=8192)
    want="'text'::text, NULL::text"+(", NULL::uuid"if stage>=200 else"")
    ck(deparse==want)
    n=p.parse_node("{DEFAULTLIST :args "+rawtext+"}");ck(p.fieldset(n)=={"args"});v=evo.listof(p.field(n,"args"));ck(len(v)==(3 if stage>=200 else 2))
    prev.const(v[0],25,"text");prev.const(v[1],25,None)
    if stage>=200:
        c=raw.start_fields(v[2],"CONST","consttype consttypmod constcollid constlen constbyval constisnull location constvalue")
        ck(c=={"consttype":"2950","consttypmod":"-1","constcollid":"0","constlen":"16","constbyval":"false","constisnull":"true","location":"@source-offset","constvalue":"<>"})
def parse_fns(b,stage,st,t):
    stage_ok(stage);ck(type(st)is Stock and type(t)is Table);x=ph.frame(b,65536);ck(type(x)is list and len(x)==8 and ph.equal(x[1:4],[1,1,True])and m.oid(x[7]))
    f=x[0];ck(type(f)is list and len(f)==2 and all(type(q)is list and len(q)==35 and m.oid(q[1])for q in f)and f[0][1]!=f[1][1])
    normal=[];shared=[];roles=dict(st.roles)
    for i,q in enumerate(f):
        send=i==0;new=stage>=200;body=pin(200)[8:10]if send and new else([OLD_SEND_BYTES,OLD_SEND_SHA]if send else(pin(201)[8:10]if stage==201 else[OLD_MEDIA_BYTES,OLD_MEDIA_SHA]))
        types=([2950,25,25,25]+([2950]if new else[]))if send else[25,25]
        names=(["p_conversation_id","p_content","p_message_type","p_media_url"]+(["p_request_id"]if new else[]))if send else["p_bucket","p_path"]
        rights=SEND_ACL if send else MEDIA_ACL
        ck(ph.equal(q[0:1],[i])and ph.equal(q[2:13],[st.namespace,st.owner,"send_message"if send else"media_is_referenced",t.header[1]if send else 16,types,names,len(types),(3 if new else 2)if send else 0,True,True,False]))
        ck(ph.equal(q[13:28],[st.plpgsql if send else st.langsql,"v"if send else"s",True,["search_path=public"],"f","u",False,False,"100","0",0,0,True,True,True])and ph.equal(q[28:30],body))
        if send:defaults(q[30],q[31],stage)
        else:ck(q[30]is None and q[31]is None)
        ck(q[32]is False and ph.acl(q[33],"f")==rights and m.sha(q[34]))
        normal.append([1255,q[1],0,2615,st.namespace,0,"n"])
        if send:normal.extend(([1255,q[1],0,2612,st.plpgsql,0,"n"],[1255,q[1],0,1247,t.header[1],0,"n"]))
        if st.owner>=12000:shared.append([x[7],1255,q[1],0,1260,st.owner,"o"])
        for role in ("authenticated","service_role")if send else("service_role",):
            if roles[role]>=12000:shared.append([x[7],1255,q[1],0,1260,roles[role],"a"])
    ck(ph.equal(x[4],sorted(normal))and ph.equal(x[6],sorted(shared)))
    # Both source routines are quoted prosrc, not stored SQL expression trees.
    # No old send_message inbound dependencies are allowed before DROP.
    ck(type(x[5])is list and all(type(r)is list and len(r)==7 and all(type(r[k])is int for k in range(6))and r[3]==1255 and r[4]==f[1][1]and m.oid(r[0])and m.oid(r[1])and type(r[6])is str and len(r[6])==1 for r in x[5]))
    ck(x[5]==sorted(x[5]))
    return ph.freeze(x)
def effective(stage,t):
    stage_ok(stage);ck(type(t)is Table);ref=OLD_SEND if stage==199 else NEW_SEND
    out=[]
    for fn,rights in ((ref,SEND_ACL),(MEDIA,MEDIA_ACL)):
        oid=ph.lit(fn)+"::regprocedure::oid";allowed={q[0]for q in rights}
        for role in ("public","anon","authenticated","service_role"):
            r=ph.lit(role)+"::name";v=str(role in allowed).lower()
            out.extend(("has_function_privilege("+r+","+oid+",'EXECUTE') IS "+v,"has_function_privilege("+r+","+oid+",'EXECUTE WITH GRANT OPTION') IS false"))
        for role in ("anon","authenticated"):
            extra=" OR has_function_privilege(r.oid,"+oid+",'EXECUTE') IS DISTINCT FROM false"if role not in allowed else""
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+oid+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
    if stage>=200:
        # has_column_privilege(name/oid,oid,int2,text); int4->int2 is assignment-only.
        ck(type(t.columns)is tuple and 1<=len(t.columns)<=128 and type(t.columns[-1])is tuple and len(t.columns[-1])==27)
        attr=t.columns[-1];ck(type(attr[0])is int and attr[0]==len(t.columns) and attr[1]=="request_id")
        col=str(attr[0])+"::smallint";obj="'public.messages'::regclass::oid"
        for role in ("public","anon","authenticated","service_role"):
            for p in ("INSERT","UPDATE","SELECT","REFERENCES"):
                v=role=="service_role"or(role in("anon","authenticated")and p in("SELECT","REFERENCES"))
                q=ph.lit(role)+"::name,"+obj+","+col+","
                out.extend(("has_column_privilege("+q+ph.lit(p)+") IS "+str(v).lower(),"has_column_privilege("+q+ph.lit(p+" WITH GRANT OPTION")+") IS false"))
        for role in ("anon","authenticated"):
            for p in ("INSERT","UPDATE"):
                out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+ph.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_column_privilege(r.oid,"+obj+","+col+","+ph.lit(p)+") IS DISTINCT FROM false OR has_column_privilege(r.oid,"+obj+","+col+","+ph.lit(p+" WITH GRANT OPTION")+") IS DISTINCT FROM false))")
    return tuple(out)
@dataclass(frozen=True)
class Receipt:
    stage:int;stock:Stock;table:Table;index:tuple|None;functions:tuple
def logical_delta(i,b,a):
    ck(type(i)is int and i in ORDINALS and type(b)is dict and type(a)is dict)
    fn=lambda n,s,acl=False:("function_acl"if acl else"function","public",n,s)
    if i==200:
        add={("column","public","messages","request_id"),("index","public","messages",NEW_INDEX),fn("send_message","uuid,text,text,text,uuid"),fn("send_message","uuid,text,text,text,uuid",True)}
        drop={fn("send_message","uuid,text,text,text"),fn("send_message","uuid,text,text,text",True)};change=set()
    else:add=drop=set();change={fn("media_is_referenced","text,text")}
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if a[k]!=b[k]})==(add,drop,change))
    return True
def transition(i,b,a,old_directory,new_directory):
    ck(type(i)is int and i in ORDINALS and type(b)is Receipt and type(a)is Receipt and (b.stage,a.stage)==(i-1,i)and b.stock==a.stock)
    ck(type(old_directory)is frozenset and type(new_directory)is frozenset)
    if i==200:
        ck(b.index is None and a.index is not None)
        ck(b.table.header[:3]==a.table.header[:3]and a.table.header[3]==b.table.header[3]+1 and b.table.header[4:]==a.table.header[4:])
        ck(a.table.columns[:-1]==b.table.columns and len(a.table.indexes)==len(b.table.indexes)+1)
        ck(tuple(v for v in a.table.indexes if v[0]!=NEW_INDEX)==b.table.indexes)
        old,new=b.functions[0][0][1],a.functions[0][0][1];ix=a.index[0][0]
        ck(len({old,new,ix})==3 and (1255,old)in old_directory and (1255,new)not in old_directory and (1259,ix)not in old_directory)
        ck(new_directory==(old_directory-{(1255,old)})|{(1255,new),(1259,ix)})
        ck(b.functions[0][1]==a.functions[0][1]and b.functions[5]==a.functions[5]and b.functions[7]==a.functions[7])
    else:
        ck(a.table==b.table and a.index==b.index and old_directory==new_directory)
        ck(b.functions[0][0]==a.functions[0][0]and b.functions[0][1][:28]==a.functions[0][1][:28]and b.functions[0][1][28:30]!=a.functions[0][1][28:30]and b.functions[0][1][30:]==a.functions[0][1][30:] and b.functions[1:]==a.functions[1:])
    return True

def directory_sql():
    return sql("WITH n AS (SELECT oid FROM pg_namespace WHERE nspname IN('public','private','auth','storage')), d AS (SELECT 1259 AS c, t.oid FROM pg_class t JOIN n ON t.relnamespace=n.oid UNION ALL SELECT 1255, p.oid FROM pg_proc p JOIN n ON p.pronamespace=n.oid) SELECT json_agg(json_build_array(c,oid::bigint) ORDER BY c,oid)::text FROM d")
def parse_directory(b):
    x=ph.frame(b,262144);ck(type(x)is list and 1<=len(x)<=4096 and all(type(v)is list and len(v)==2 and type(v[0])is int and v[0]in(1255,1259)and m.oid(v[1])for v in x))
    ck(x==sorted(x)and len({tuple(v)for v in x})==len(x));return frozenset(tuple(v)for v in x)
def labels():return ("stock","messages","request_index","routines","directory","effective")
def capture(s,stage,table_oid,type_oid,emit):
    """Exact read-only probe adapter; only called inside active sterile
    transaction by independently approved controller after actual199."""
    import j61_control as old
    import j63_meta as prior
    stage_ok(stage)
    s.write(old.SCOPE)
    emit("stock");s.write(stock_sql());st=parse_stock(s.line(16384))
    emit("messages");s.write(table_sql());t=parse_table(s.line(131072),stage,st,table_oid,type_oid)
    emit("request_index");s.write(index_sql(stage));ix=parse_index(s.line(65536),stage,st,t)
    emit("routines");s.write(fn_sql(stage));fn=parse_fns(s.line(65536),stage,st,t)
    emit("directory");s.write(directory_sql());d=parse_directory(s.line(262144))
    emit("effective");old.scalar(s,prior.bool_sql(effective(stage,t)))
    s.write(old.RESTORE)
    return Receipt(stage,st,t,ix,fn),d

def run(*_):raise ValueError("HELD: raw199 and full catalog closure required; no SQL")
