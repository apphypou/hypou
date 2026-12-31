"""HELD exact J75 #187 one-row avatar bucket metadata pre/post proof.
No runtime entry, no SQL execution on import, no provider/worker/app routine.
Requires actual186 exact rebind and a separately reviewed full #187 scope.
"""
import hashlib,re,stat
from pathlib import Path
from dataclasses import dataclass
import j61_control as old
import j63_meta as prior
import j62_policy as p
import j62_rte_evolution as evo
import j66_receipts as r66
import j68_meta as h68
import j68_raw as raw
ck=prior.ck
PIN=("supabase/migrations/20261022190000_local_qa_business_guards.sql",22615,"a19762e407a34699e6f6c4194312fc6d6a32975d1d80a0060ca78b1187af481c","ca06501b4152d4e2a4e480ab5742066a919846bf")
DERIVATIVE=(22601,"1b9b11210dadcb4ac4f1a1efa4104dfe86b2089e63ee78019046ae45ff2f28f7")
UPDATE=(18710,18871,"754abad048f987c205f91ee2683f06a1460bf06d705b82790a49265a0edf36be")
UPDATE_BYTES=b"UPDATE storage.buckets SET file_size_limit=15728640,allowed_mime_types=ARRAY['image/jpeg','image/png','image/webp','image/heic','image/heif'] WHERE id='avatars';"
MIMES=("image/jpeg","image/png","image/webp","image/heic","image/heif")
BUCKETS=("avatars","chat-media","chat-media-private","item-images","item-videos")
def sha(x):return hashlib.sha256(x).hexdigest()
def admit(source):
    ck(type(source)is bytes and len(source)==PIN[1]and sha(source)==PIN[2]and hashlib.sha1(b"blob "+str(PIN[1]).encode()+b"\0"+source).hexdigest()==PIN[3])
    ck(source[:7]==b"BEGIN;\n"and source[-7:]==b"COMMIT;"and not source.endswith(b"\n"))
    ck(sha(source[:7])=="b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"and sha(source[-7:])=="2db35aa37c4005aa96055e900adc9bfbbd70d106820fefcb83216b7cc3f95422")
    a,b,h=UPDATE;ck(source[a:b]==UPDATE_BYTES and sha(source[a:b])==h and source.count(UPDATE_BYTES)==1)
    derived=source[7:-7]
    ck(len(derived)==DERIVATIVE[0]and sha(derived)==DERIVATIVE[1]and derived.endswith(b"\n")and derived.count(UPDATE_BYTES)==1 and derived[a-7:b-7]==UPDATE_BYTES)
    return derived
def read_source(root):
    f=root/PIN[0];ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==PIN[1]);source=f.read_bytes();admit(source);return source
def parse_buckets(frame,digest):
    ck(prior.digest(digest))
    rows=r66.parse_buckets(frame,165,digest);ck(h68.bucket_gate(rows,167)is True)
    data=[r66.obj(v)for v in rows]
    ck(tuple(x["id"]for x in data)==BUCKETS and all(x["name"]==x["id"]for x in data))
    x=data[0]
    ck(x["id"]=="avatars"and x["public"]is True and type(x["file_size_limit"])is int and x["file_size_limit"]==15728640 and x["allowed_mime_types"]==list(MIMES))
    ck(x["type"]=="STANDARD"and x["versioning_status"]=="DISABLED"and x["lifecycle_configuration"]is None and x["lifecycle_configuration_generation"]is None)
    ck(r66.bucket_hash(rows)==digest);return rows
# All SQL below is exclusively metadata/row-value reads; no query is executed
# by importing this held helper. Future controller must call capture on the
# same sterile exact transaction, then compare post and independent readback.
SAFETY=(
 "current_user='postgres' AND session_user='postgres' AND current_database()='postgres' AND inet_client_addr() IS NULL AND current_setting('session_replication_role')='origin' AND current_setting('server_version_num')='170012'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT pg_has_role('postgres','supabase_storage_admin','MEMBER') AND NOT pg_has_role('postgres','supabase_storage_admin','USAGE') AND NOT pg_has_role('postgres','supabase_storage_admin','SET')",
 "has_schema_privilege('postgres','storage','USAGE') AND has_table_privilege('postgres','storage.buckets','SELECT') AND has_table_privilege('postgres','storage.buckets','UPDATE') AND has_table_privilege('postgres','storage.buckets','UPDATE WITH GRANT OPTION') AND has_column_privilege('postgres','storage.buckets','id','SELECT') AND has_column_privilege('postgres','storage.buckets','file_size_limit','UPDATE') AND has_column_privilege('postgres','storage.buckets','allowed_mime_types','UPDATE')",
 "((SELECT count(*) FROM pg_constraint WHERE confrelid='storage.buckets'::regclass AND contype='f')=4) AND NOT EXISTS(SELECT 1 FROM pg_rewrite WHERE ev_class='storage.buckets'::regclass) AND NOT EXISTS(SELECT 1 FROM pg_inherits WHERE inhrelid='storage.buckets'::regclass OR inhparent='storage.buckets'::regclass)",
 "NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM storage.s3_multipart_uploads) AND NOT EXISTS(SELECT 1 FROM storage.s3_multipart_uploads_parts) AND NOT EXISTS(SELECT 1 FROM storage.bucket_lifecycle_states) AND NOT EXISTS(SELECT 1 FROM auth.users) AND NOT EXISTS(SELECT 1 FROM public.background_jobs)",
 "(SELECT count(*) FROM storage.buckets)=5 AND (SELECT count(*) FROM storage.buckets WHERE id='avatars')=1",
 "EXISTS(SELECT 1 FROM storage.buckets WHERE id='avatars' AND name='avatars' AND public IS TRUE AND file_size_limit=15728640 AND allowed_mime_types=ARRAY['image/jpeg','image/png','image/webp','image/heic','image/heif']::text[] AND array_dims(allowed_mime_types)='[1:5]' AND type='STANDARD'::storage.buckettype AND versioning_status='DISABLED' AND lifecycle_configuration IS NULL AND lifecycle_configuration_generation IS NULL)",
 "NOT EXISTS(SELECT 1 FROM pg_stat_activity WHERE pid<>pg_backend_pid() AND (backend_type='client backend' OR client_addr IS NOT NULL OR backend_type~*'pg_net|pg_cron|logical replication worker'))",
 "NOT EXISTS(SELECT 1 FROM pg_depend d JOIN pg_constraint c ON d.classid='pg_constraint'::regclass AND d.objid=c.oid JOIN pg_proc f ON d.refclassid='pg_proc'::regclass AND d.refobjid=f.oid JOIN pg_namespace n ON n.oid=f.pronamespace WHERE c.conrelid='storage.buckets'::regclass AND n.nspname<>'pg_catalog')",
)

# Pinned pg_operator.dat / pg_proc.dat REL_17_12 identity checks. The raw
# AST proof also validates every invocation's result, arguments and collation.
OP_IDENT=(
 (91,"=",60,16,16,16),(98,"=",67,25,25,16),(523,"<=",149,23,23,16),
 (525,">=",150,23,23,16),(3516,"=",3508,3500,3500,16),
 (3211,"->",3478,3802,25,3802),(3247,"?",4047,3802,25,16),
)
FN_IDENT=(
 (60,"booleq",16,(16,16)),(67,"texteq",16,(25,25)),(149,"int4le",16,(23,23)),
 (150,"int4ge",16,(23,23)),(3508,"enum_eq",16,(3500,3500)),
 (3478,"jsonb_object_field",3802,(3802,25)),(4047,"jsonb_exists",16,(3802,25)),
 (3207,"jsonb_array_length",23,(3802,)),(3210,"jsonb_typeof",25,(3802,)),
 (1655,"RI_FKey_noaction_upd",2279,()),
)
def builtin_gates():
    def lit(x):return "'"+x.replace("'","''")+"'"
    out=[]
    for oid,n,fn,l,r,t in OP_IDENT:
        out.append("EXISTS(SELECT 1 FROM pg_operator o JOIN pg_namespace n ON n.oid=o.oprnamespace WHERE o.oid="+str(oid)+" AND n.nspname='pg_catalog' AND o.oprname="+lit(n)+" AND o.oprcode="+str(fn)+" AND o.oprleft="+str(l)+" AND o.oprright="+str(r)+" AND o.oprresult="+str(t)+")")
    for oid,n,t,args in FN_IDENT:
        out.append("EXISTS(SELECT 1 FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace JOIN pg_language l ON l.oid=p.prolang WHERE p.oid="+str(oid)+" AND n.nspname='pg_catalog' AND l.lanname='internal' AND p.proname="+lit(n)+" AND p.prosrc="+lit(n)+" AND p.prokind='f' AND NOT p.proretset AND p.prorettype="+str(t)+" AND ARRAY(SELECT x::bigint FROM unnest(p.proargtypes::oid[])x)=ARRAY["+','.join(map(str,args))+"]::bigint[])")
    out.append("EXISTS(SELECT 1 FROM pg_am a JOIN pg_proc f ON f.oid=a.amhandler JOIN pg_namespace n ON n.oid=f.pronamespace WHERE a.oid=403 AND a.amname='btree' AND a.amtype='i' AND n.nspname='pg_catalog' AND f.proname='bthandler')")
    out.append("NOT EXISTS(SELECT 1 FROM pg_opclass o JOIN pg_namespace n ON n.oid=o.opcnamespace JOIN pg_amproc a ON a.amprocfamily=o.opcfamily JOIN pg_proc f ON f.oid=a.amproc JOIN pg_namespace fn ON fn.oid=f.pronamespace JOIN pg_language l ON l.oid=f.prolang WHERE n.nspname='pg_catalog' AND o.opcname='text_ops' AND o.opcmethod=403 AND (fn.nspname<>'pg_catalog' OR l.lanname<>'internal'))")
    return tuple(out)
def gates(phase):
    ck(phase in("pre","post","fresh"))
    return SAFETY+builtin_gates()+("current_setting('transaction_isolation')='repeatable read' AND current_setting('transaction_read_only')='"+("on"if phase=="fresh"else"off")+"'",)
SCHEMA_CAP=65536
SCHEMA_SQL=b"""WITH rel AS (SELECT c.* FROM pg_class c WHERE c.oid='storage.buckets'::regclass), e AS (SELECT 'storage.buckettype'::regtype::oid AS oid)
SELECT json_build_array(
r.oid::bigint,r.relowner::bigint,pg_get_userbyid(r.relowner)::text,r.relkind::text,r.relrowsecurity,r.relforcerowsecurity,r.relispartition,r.relpersistence::text,r.relhasrules,encode(sha256(convert_to(to_jsonb(r)::text,'UTF8')),'hex'),
e.oid::bigint,(SELECT json_agg(json_build_array(q.oid::bigint,q.enumlabel::text) ORDER BY q.enumsortorder) FROM pg_enum q WHERE q.enumtypid=e.oid),
(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped,a.attgenerated::text,a.attidentity::text,a.attnotnull,encode(sha256(convert_to(to_jsonb(a)::text,'UTF8')),'hex')) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0),
(SELECT json_agg(json_build_array(c.relname::text,i.indexrelid::bigint,c.relam::bigint,i.indisprimary,i.indisunique,i.indisvalid,i.indisready,i.indislive,i.indnkeyatts,i.indnatts,i.indkey::smallint[],i.indoption::smallint[],i.indcollation::oid[]::bigint[],
 ARRAY(SELECT json_build_array(n.nspname::text,o.opcname::text,o.opcintype::bigint,o.opcmethod::bigint) FROM unnest(i.indclass::oid[]) WITH ORDINALITY v(oid,k) JOIN pg_opclass o ON o.oid=v.oid JOIN pg_namespace n ON n.oid=o.opcnamespace ORDER BY v.k),i.indexprs IS NULL,i.indpred IS NULL,encode(sha256(convert_to(jsonb_build_array(to_jsonb(c),to_jsonb(i))::text,'UTF8')),'hex')) ORDER BY c.relname::text COLLATE "C") FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid WHERE i.indrelid=r.oid),
(SELECT json_agg(json_build_array(c.conname::text,c.oid::bigint,c.contype::text,c.conindid::bigint,c.convalidated,c.condeferrable,c.condeferred,c.conparentid::bigint,c.conislocal,c.coninhcount,c.conkey,c.conbin::text,encode(sha256(convert_to(to_jsonb(c)::text,'UTF8')),'hex')) ORDER BY c.conname::text COLLATE "C") FROM pg_constraint c WHERE c.conrelid=r.oid)
)::text FROM rel r CROSS JOIN e;
"""
# Explicit source directory.
ATTRS=(("id",25,100,True),("name",25,100,True),("owner",2950,0,False),("created_at",1184,0,False),("updated_at",1184,0,False),("public",16,0,False),("avif_autodetection",16,0,False),("file_size_limit",20,0,False),("allowed_mime_types",1009,100,False),("owner_id",25,100,False),("type",None,0,True),("versioning_status",25,100,True),("lifecycle_configuration",3802,0,False),("lifecycle_configuration_generation",2950,0,False))
CHECK_KEYS={
 "buckets_lifecycle_configuration_pair_check":(13,14),
 "buckets_lifecycle_configuration_shape_check":(13,),
 "buckets_lifecycle_configuration_standard_only_check":(11,13,14),
 "buckets_versioning_standard_only_check":(11,12),
 "buckets_versioning_status_check":(12,),
}
# Exact builtin and enum-node proof; no user routine or generic operator.
OPS={91:(60,16,16,16,0),98:(67,25,25,16,100),523:(149,23,23,16,0),525:(150,23,23,16,0),3516:(3508,None,None,16,0),3211:(3478,3802,25,3802,100),3247:(4047,3802,25,16,100)}
FNS={3207:(3802,23,0),3210:(3802,25,100)}
def fields(d,keys):ck(set(d)==set(keys.split()))
def datum(n,typ,enum_oid,labels):
    ck(isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    d={k:p.field(n,k)for k in p.fieldset(n)-{"constvalue"}}
    ck(d["consttype"]==str(typ)and d["consttypmod"]=="-1"and d["constisnull"]=="false"and d["location"]=="@source-offset")
    cv=tuple(v for k,v in n.fields if k==":constvalue")
    ck(len(cv)==1 and len(cv[0])==2 and isinstance(cv[0][1],p.Group)and cv[0][1].bracket=="[")
    vals=cv[0][1].values;ck(all(type(x)is str and x==str(int(x))and -128<=int(x)<=127 for x in vals));b=bytes(int(x)%256 for x in vals)
    if typ==25:
        ck(d["constcollid"]=="100"and d["constlen"]=="-1"and d["constbyval"]=="false"and len(b)>4 and cv[0][0]==str(len(b))and int.from_bytes(b[:4],"little")==len(b)<<2)
        v=b[4:].decode("UTF8");ck(v in("DISABLED","ENABLED","SUSPENDED","object","rules","array"));return v
    if typ==16:
        ck(d["constcollid"]=="0"and d["constlen"]=="1"and d["constbyval"]=="true"and cv[0][0]=="1"and len(b)==8 and b[1:]==b"\0"*7 and b[0]in(0,1));return bool(b[0])
    ck(typ in(23,enum_oid)and d["constcollid"]=="0"and d["constlen"]=="4"and d["constbyval"]=="true"and cv[0][0]=="4"and len(b)==8)
    ck(b[4:]==b"\0"*4);v=int.from_bytes(b[:4],"little",signed=(typ==23))
    if typ==23:ck(v in(1,1000));return v
    ck(v in labels.values());return next(k for k,t in labels.items()if t==v)
def project(n,cols,enum_oid,labels,varno=1):
    ck(isinstance(n,p.Node));tag=n.tag
    if tag=="VAR":
        a=int(p.field(n,"varattno"));ck(1<=a<=len(cols));col=cols[a-1]
        evo.var(n,varno,col);return ("var",col.name),col.typ
    if tag=="CONST":
        t=int(p.field(n,"consttype"));return ("const",datum(n,t,enum_oid,labels)),t
    if tag=="NULLTEST":
        d=raw.start_fields(n,tag,"arg nulltesttype argisrow location")
        ck(d["nulltesttype"]in("0","1")and d["argisrow"]=="false"and d["location"]=="@source-offset")
        a,_=project(d["arg"],cols,enum_oid,labels,varno);return ("isnull"if d["nulltesttype"]=="0"else"isnotnull",a),16
    if tag=="BOOLEXPR":
        d=raw.start_fields(n,tag,"boolop args location");ck(d["boolop"]in("and","or")and d["location"]=="@source-offset")
        xs=[project(x,cols,enum_oid,labels,varno)for x in evo.listof(d["args"])];ck(len(xs)>=2 and all(t==16 for _,t in xs))
        return (d["boolop"],)+tuple(x for x,_ in xs),16
    if tag=="OPEXPR":
        d=raw.start_fields(n,tag,"opno opfuncid opresulttype opretset opcollid inputcollid args location")
        op=int(d["opno"]);ck(op in OPS);fn,lt,rt,res,ic=OPS[op];lt=enum_oid if lt is None else lt;rt=enum_oid if rt is None else rt
        ck({k:v for k,v in d.items()if k!="args"}=={"opno":str(op),"opfuncid":str(fn),"opresulttype":str(res),"opretset":"false","opcollid":"0","inputcollid":str(ic),"location":"@source-offset"})
        a,b=evo.listof(d["args"]);x,xt=project(a,cols,enum_oid,labels,varno);y,yt=project(b,cols,enum_oid,labels,varno)
        ck((xt,yt)==(lt,rt));return("op",op,x,y),res
    if tag=="FUNCEXPR":
        d=raw.start_fields(n,tag,"funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
        fn=int(d["funcid"]);ck(fn in FNS);at,ret,co=FNS[fn]
        ck({k:v for k,v in d.items()if k!="args"}=={"funcid":str(fn),"funcresulttype":str(ret),"funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":str(co),"inputcollid":"0","location":"@source-offset"})
        x,xt=project(p.one_list(d["args"]),cols,enum_oid,labels,varno);ck(xt==at);return("fn",fn,x),ret
    if tag=="SCALARARRAYOPEXPR":
        d=raw.start_fields(n,tag,"opno opfuncid hashfuncid negfuncid useOr inputcollid args location")
        ck({k:v for k,v in d.items()if k!="args"}=={"opno":"98","opfuncid":"67","hashfuncid":"0","negfuncid":"0","useOr":"true","inputcollid":"100","location":"@source-offset"})
        a,b=evo.listof(d["args"]);x,xt=project(a,cols,enum_oid,labels,varno);ck(xt==25)
        q=raw.start_fields(b,"ARRAYEXPR","array_typeid array_collid element_typeid elements multidims location")
        ck({k:v for k,v in q.items()if k!="elements"}=={"array_typeid":"1009","array_collid":"100","element_typeid":"25","multidims":"false","location":"@source-offset"})
        xs=[project(v,cols,enum_oid,labels,varno)for v in evo.listof(q["elements"])];ck(len(xs)==3 and all(t==25 for _,t in xs))
        return("in",x,tuple(y for y,_ in xs)),16
    if tag=="CASEEXPR":
        d=raw.start_fields(n,tag,"casetype casecollid arg args defresult location");ck(d["casetype"]=="16"and d["casecollid"]=="0"and d["arg"]=="<>"and d["location"]=="@source-offset")
        w=raw.start_fields(p.one_list(d["args"]),"CASEWHEN","expr result location");ck(w["location"]=="@source-offset")
        x,xt=project(w["expr"],cols,enum_oid,labels,varno);y,yt=project(w["result"],cols,enum_oid,labels,varno);z,zt=project(d["defresult"],cols,enum_oid,labels,varno)
        ck(xt==yt==zt==16);return("case",x,y,z),16
    ck(False)
def v(n):return("var",n)
def literal(x):return("const",x)
def op(i,a,b):return("op",i,a,b)
def f(i,a):return("fn",i,a)
def isnull(n):return("isnull",v(n))
LC="lifecycle_configuration";GEN="lifecycle_configuration_generation";VER="versioning_status"
R=op(3211,v(LC),literal("rules"))
EXPECTED={
 "buckets_lifecycle_configuration_pair_check":op(91,isnull(LC),isnull(GEN)),
 "buckets_lifecycle_configuration_shape_check":("or",isnull(LC),("and",op(98,f(3210,v(LC)),literal("object")),op(3247,v(LC),literal("rules")),("case",op(98,f(3210,R),literal("array")),("and",op(525,f(3207,R),literal(1)),op(523,f(3207,R),literal(1000))),literal(False)))),
 "buckets_lifecycle_configuration_standard_only_check":("or",op(3516,v("type"),literal("STANDARD")),("and",isnull(LC),isnull(GEN))),
 "buckets_versioning_standard_only_check":("or",op(3516,v("type"),literal("STANDARD")),op(98,v(VER),literal("DISABLED"))),
 "buckets_versioning_status_check":("in",v(VER),tuple(literal(n)for n in ("DISABLED","ENABLED","SUSPENDED"))),
}

@dataclass(frozen=True)
class Schema:
    rel:int
    owner:int
    enum:int
    labels:tuple
    cols:tuple
    attrs:tuple
    indexes:tuple
    pk:int
    constraints:tuple
    digest:str
def parse_schema(frame):
    a=p.frame(frame,SCHEMA_CAP)
    ck(type(a)is list and len(a)==15 and prior.oid(a[0])and prior.oid(a[1])and a[2:9]==["supabase_storage_admin","r",True,False,False,"p",False]and all(type(a[i])is bool for i in (4,5,6,8))and prior.digest(a[9])and prior.oid(a[10]))
    rel,owner,enum=a[0],a[1],a[10];es=a[11]
    ck(type(es)is list and len(es)==3)
    labels={}
    for x,n in zip(es,("STANDARD","ANALYTICS","VECTOR")):
        ck(type(x)is list and len(x)==2 and prior.oid(x[0])and x[1]==n);labels[n]=x[0]
    ck(len(set(labels.values()))==3)
    ck(type(a[12])is list and len(a[12])==len(ATTRS));cols=[];attrs=[]
    for i,(x,(name,typ,coll,nn))in enumerate(zip(a[12],ATTRS),1):
        typ=enum if typ is None else typ
        ck(type(x)is list and len(x)==10 and type(x[0])is int and x[0]==i and x[1]==name and type(x[2])is int and x[2]==typ and type(x[3])is int and x[3]==-1 and type(x[4])is int and x[4]==coll and x[5]is False and x[6]==x[7]==""and x[8]is nn and prior.digest(x[9]))
        cols.append(evo.Col(i,name,typ,name,-1,coll));attrs.append(tuple(x))
    ck(type(a[13])is list and len(a[13])==2);indexes=[];pk=None
    for x,(name,primary,att)in zip(a[13],(("bname",False,2),("buckets_pkey",True,1))):
        ck(type(x)is list and len(x)==17 and x[0]==name and prior.oid(x[1])and type(x[2])is int and x[2]==403 and x[3]is primary and all(z is True for z in x[4:8])and type(x[8])is int and type(x[9])is int and x[8:10]==[1,1])
        ck(x[10]==[att]and x[11]==[0]and x[12]==[100]and x[13]==[["pg_catalog","text_ops",25,403]]and x[14]is True and x[15]is True and prior.digest(x[16]))
        if primary:pk=x[1]
        indexes.append(tuple(x))
    ck(prior.oid(pk)and len({x[1]for x in indexes})==2)
    ck(type(a[14])is list and len(a[14])==6);cons=[]
    names=tuple(sorted(set(CHECK_KEYS)|{"buckets_pkey"}))
    for x,n in zip(a[14],names):
        ck(type(x)is list and len(x)==13 and x[0]==n and prior.oid(x[1])and x[4]is True and x[5]is False and x[6]is False and type(x[7])is int and x[7]==0 and x[8]is True and type(x[9])is int and x[9]==0 and prior.digest(x[12]))
        if n=="buckets_pkey":
            ck(x[2]=="p"and x[3]==pk and x[10]==[1]and x[11]is None)
        else:
            ck(x[2]=="c"and type(x[3])is int and x[3]==0 and type(x[10])is list and all(type(t)is int for t in x[10])and len(x[10])==len(CHECK_KEYS[n])and set(x[10])==set(CHECK_KEYS[n])and type(x[11])is str)
            ck(project(p.parse_node(x[11]),tuple(cols),enum,labels)==(EXPECTED[n],16))
        cons.append(tuple(x))
    ck(len({x[1]for x in cons})==6)
    return Schema(rel,owner,enum,tuple(labels.items()),tuple(cols),tuple(attrs),tuple(indexes),pk,tuple(cons),a[9])
FK_CAP=16384
FK_SQL=b"""SELECT json_agg(json_build_array(c.conname::text,c.oid::bigint,n.nspname::text,r.relname::text,r.oid::bigint,c.confrelid::bigint,c.conindid::bigint,c.contype::text,c.convalidated,c.condeferrable,c.condeferred,c.conparentid::bigint,c.conislocal,c.coninhcount,c.confupdtype::text,c.confdeltype::text,c.confmatchtype::text,c.conkey,c.confkey,c.conpfeqop::bigint[],c.conppeqop::bigint[],c.conffeqop::bigint[],a.attname::text,a.atttypid::bigint,a.attisdropped,encode(sha256(convert_to(to_jsonb(c)::text,'UTF8')),'hex')) ORDER BY c.conname::text COLLATE "C")::text FROM pg_constraint c JOIN pg_class r ON r.oid=c.conrelid JOIN pg_namespace n ON n.oid=r.relnamespace JOIN pg_attribute a ON a.attrelid=r.oid AND a.attnum=c.conkey[1] WHERE c.confrelid='storage.buckets'::regclass AND c.contype='f';
"""
# All four actual pinned FKs. Ignored #0026 never creates prefixes.
FKS={
 "bucket_lifecycle_states_bucket_id_fkey":("bucket_lifecycle_states",1,"c"),
 "objects_bucketId_fkey":("objects",2,"a"),
 "s3_multipart_uploads_bucket_id_fkey":("s3_multipart_uploads",4,"a"),
 "s3_multipart_uploads_parts_bucket_id_fkey":("s3_multipart_uploads_parts",5,"a"),
}
def parse_fks(frame,schema):
    ck(isinstance(schema,Schema));rows=p.frame(frame,FK_CAP);ck(type(rows)is list and len(rows)==4);out={}
    for x,n in zip(rows,sorted(FKS)):
        child,att,delete=FKS[n]
        ck(type(x)is list and len(x)==26 and x[0]==n and prior.oid(x[1])and x[2:4]==["storage",child]and prior.oid(x[4])and x[5]==schema.rel and x[6]==schema.pk and x[7]=="f")
        ck(x[8]is True and x[9]is False and x[10]is False and type(x[11])is int and x[11]==0 and x[12]is True and type(x[13])is int and x[13]==0)
        ck(x[14:22]==["a",delete,"s",[att],[1],[98],[98],[98]]and x[22]=="bucket_id"and type(x[23])is int and x[23]==25 and x[24]is False and prior.digest(x[25]))
        out[n]=tuple(x)
    ck(len({r[1]for r in out.values()})==4 and len({r[4]for r in out.values()})==4 and all(r[4]!=schema.rel for r in out.values()))
    return out
TRIGGER_CAP=32768
TRIGGER_SQL=b"""SELECT json_agg(json_build_array(t.tgname::text,t.oid::bigint,t.tgrelid::bigint,t.tgfoid::bigint,n.nspname::text,f.proname::text,f.pronargs,f.prorettype::bigint,f.prokind::text,t.tgtype,t.tgenabled::text,t.tgisinternal,t.tgattr::smallint[],t.tgparentid::bigint,t.tgconstrrelid::bigint,t.tgconstrindid::bigint,t.tgconstraint::bigint,t.tgdeferrable,t.tginitdeferred,t.tgnargs,encode(t.tgargs,'hex'),t.tgqual::text,t.tgoldtable IS NULL,t.tgnewtable IS NULL,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex')) ORDER BY t.tgname::text COLLATE "C")::text FROM pg_trigger t JOIN pg_proc f ON f.oid=t.tgfoid JOIN pg_namespace n ON n.oid=f.pronamespace WHERE t.tgrelid='storage.buckets'::regclass AND (t.tgtype::int&16)=16;
"""
# No arbitrary disjoint trigger allowance: exact pinned six noninternal names,
# function identity, source column tuple, bit flags and WHEN/argument presence.
UPDATE_TRIGGERS={
 "enforce_bucket_name_length_trigger":("enforce_bucket_name_length",23,(2,),0,"",False),
 "protect_bucket_control_update":("protect_bucket_control_columns",19,(13,14),0,"",False),
 "protect_bucket_control_update_role":("enforce_bucket_lifecycle_service_role",17,(13,14),1,"736572766963655f726f6c6500",False),
 "enforce_versioning_status_transition":("enforce_versioning_status_transition",19,(12,),0,"",False),
 "wake_lifecycle_on_versioning_enable":("wake_lifecycle_state",17,(12,),0,"",True),
 "wake_lifecycle_on_policy_write":("wake_lifecycle_state",21,(14,),0,"",False),
}
def parse_triggers(frame,schema,fks):
    ck(isinstance(schema,Schema)and type(fks)is dict and set(fks)==set(FKS))
    rows=p.frame(frame,TRIGGER_CAP);ck(type(rows)is list and len(rows)==10)
    out={};seenf=set();internal={};fnids={}
    for x in rows:
        ck(type(x)is list and len(x)==25 and type(x[0])is str and x[0]not in out and prior.oid(x[1])and x[2]==schema.rel and prior.oid(x[3])and type(x[6])is int and x[6]==0 and x[7]==2279 and x[8]=="f"and type(x[9])is int and x[10]=="O"and type(x[11])is bool and type(x[12])is list and type(x[13])is int and x[13]==0 and x[17]is False and x[18]is False and x[22]is True and x[23]is True and prior.digest(x[24]))
        if x[11]:
            ck(x[0]=="RI_ConstraintTrigger_a_"+str(x[1])and (x[3],x[4],x[5],x[9],x[12])==(1655,"pg_catalog","RI_FKey_noaction_upd",17,[]))
            fk=[(k,v)for k,v in fks.items()if v[1]==x[16]];ck(len(fk)==1)
            n,fkrow=fk[0];ck(n not in seenf and x[14:17]==[fkrow[4],schema.pk,fkrow[1]]and type(x[19])is int and x[19]==0 and x[20]==""and x[21]is None)
            seenf.add(n);internal[n]=x[1]
        else:
            ck(x[0]in UPDATE_TRIGGERS);fn,typ,cols,argc,arghex,when=UPDATE_TRIGGERS[x[0]]
            ck(x[4:6]==["storage",fn]and x[9]==typ and x[12]==list(cols)and not(set(cols)&{8,9})and x[14:17]==[0,0,0]and type(x[19])is int and x[19]==argc and x[20]==arghex and ((x[21]is not None)is when))
            ck(fnids.setdefault(fn,x[3])==x[3])
            if when:
                ck(type(x[21])is str and project(p.parse_node(x[21]),schema.cols,schema.enum,dict(schema.labels),varno=2)==(("isnotnull",v("lifecycle_configuration")),16))
        out[x[0]]=tuple(x)
    ck(tuple(out)==tuple(sorted(out))and len({x[1]for x in out.values()})==len(out)and set(seenf)==set(FKS)and set(out)-{"RI_ConstraintTrigger_a_"+str(v)for v in internal.values()}==set(UPDATE_TRIGGERS))
    ck(len(set(fnids.values()))==len(fnids)and 1655 not in fnids.values())
    return out
@dataclass(frozen=True)
class Receipt:
    digest:str
    buckets:tuple
    schema:Schema
    fks:dict
    triggers:dict
def labels():return ("j75_avatar_safety","j75_avatar_buckets","j75_avatar_schema","j75_avatar_fk","j75_avatar_triggers")
def capture(s,digest,prior_rows,phase,emit):
    ck(prior.digest(digest)and type(prior_rows)is tuple and len(prior_rows)==5 and r66.bucket_hash(prior_rows)==digest)
    s.write(old.SCOPE);emit("j75_avatar_safety");old.scalar(s,prior.bool_sql(gates(phase)))
    emit("j75_avatar_buckets");s.write(r66.BUCKET_SQL);buckets=parse_buckets(s.line(r66.BUCKET_CAP),digest);ck(buckets==prior_rows)
    emit("j75_avatar_schema");s.write(SCHEMA_SQL);schema=parse_schema(s.line(SCHEMA_CAP))
    emit("j75_avatar_fk");s.write(FK_SQL);fks=parse_fks(s.line(FK_CAP),schema)
    emit("j75_avatar_triggers");s.write(TRIGGER_SQL);triggers=parse_triggers(s.line(TRIGGER_CAP),schema,fks)
    s.write(old.RESTORE);return Receipt(digest,buckets,schema,fks,triggers)
def invariant(before,after,fresh):
    ck(all(isinstance(x,Receipt)for x in(before,after,fresh))and before==after==fresh)
    ck(r66.bucket_hash(before.buckets)==before.digest and len(before.fks)==4 and len(before.triggers)==10);return True
def run(*_args,**_kwargs):
    raise old.HOLD("J75 one-row metadata proof held: actual186 and independently reviewed full #187 scope required")
