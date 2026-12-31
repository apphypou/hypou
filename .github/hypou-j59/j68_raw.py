"""Held J68 exact semantic projection from actual PostgreSQL 17 policy nodes.
Companion to bounded source deparse checker, with no SQL execution.
Only exact source-derived expression grammar; all accepted raw snapshots
must also compare byte-for-byte during the later independent fresh readback.
"""
from dataclasses import dataclass
import json
import j62_policy as p
import j62_rte_evolution as evo
import j63_meta as prior
import j68_predicates as q
ck=prior.ck
COLL=100;BOOL=16;INT=23;TEXT=25;TEXT_ARRAY=1009;UUID=2950
TYPES={n:UUID if n in ("id","item_id","user_id")else TEXT for n in q.REFS}
FNS=(
 ("auth.uid()","auth.uid",None,(),UUID),
 ("public.is_staff(uuid)","public.is_staff",None,(UUID,),BOOL),
 ("storage.foldername(text)","storage.foldername",None,(TEXT,),TEXT_ARRAY),
 ("pg_catalog.split_part(text,text,integer)","pg_catalog.split_part",2088,(TEXT,TEXT,INT),TEXT),
 ("pg_catalog.right(text,integer)","pg_catalog.right",3061,(TEXT,INT),TEXT),
 ("pg_catalog.length(text)","pg_catalog.length",1317,(TEXT,),INT),
)
OPS=(
 ("pg_catalog.=(text,text)","=",98,67,TEXT,BOOL),
 ("pg_catalog.<>(text,text)","<>",531,157,TEXT,BOOL),
 ("pg_catalog.~(text,text)","~",641,1254,TEXT,BOOL),
 ("pg_catalog.||(text,text)","||",654,1258,TEXT,TEXT),
 ("pg_catalog.=(uuid,uuid)","=",2972,2956,UUID,BOOL),
)
@dataclass(frozen=True)
class Context:
    rels:dict
    functions:dict
    operators:dict
def lit(x):return "'"+x.replace("'","''")+"'"
REL_VALUES=",".join("("+",".join(map(lit,(a,*names)))+")"for a,names in q.NAMES.items())
FN_VALUES=",".join("("+str(j)+","+lit(t[0])+")"for j,t in enumerate(FNS))
OP_VALUES=",".join("("+str(j)+","+lit(t[0])+")"for j,t in enumerate(OPS))
CAT_SQL=("WITH wanted(a,n,t) AS (VALUES "+REL_VALUES+"), rels AS (SELECT w.a,c.oid,c.relkind,c.relname FROM wanted w JOIN pg_namespace n ON n.nspname=w.n JOIN pg_class c ON c.relnamespace=n.oid AND c.relname=w.t), fw(i,sig) AS (VALUES "+FN_VALUES+"), ow(i,sig) AS (VALUES "+OP_VALUES+") "
 "SELECT json_build_array(current_setting('standard_conforming_strings'), 'pg_catalog.\"default\"'::regcollation::oid::bigint,"
 "(SELECT json_agg(json_build_array(r.a,r.oid::bigint,r.relkind::text,r.relname::text,(SELECT json_agg(json_build_array(a.attnum,a.attname::text,a.atttypid::bigint,format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped) ORDER BY a.attnum) FROM pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0 AND (r.a<>'objects' OR (NOT a.attisdropped AND a.attname IN ('id','user_id','status','item_id','image_url','video_url','thumbnail_url','bucket_id','name'))))) ORDER BY r.a COLLATE \"C\") FROM rels r),"
 "(SELECT json_agg(json_build_array(w.i,p.oid::bigint,p.prorettype::bigint,ARRAY(SELECT v::bigint FROM unnest(p.proargtypes::oid[])v),p.proretset,p.prokind::text) ORDER BY w.i) FROM fw w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)),"
 "(SELECT json_agg(json_build_array(w.i,o.oid::bigint,o.oprcode::oid::bigint,o.oprleft::bigint,o.oprright::bigint,o.oprresult::bigint) ORDER BY w.i) FROM ow w JOIN pg_operator o ON o.oid=to_regoperator(w.sig)), ARRAY(SELECT a.attnum FROM pg_attribute a WHERE a.attrelid='storage.objects'::regclass AND a.attnum>0 AND a.attisdropped ORDER BY a.attnum))::text;\n").encode()
CAT_CAP=65536
# Diagnostic-only rejection directory. Fixed ordinals belong to source
# arrays, never observed relation/column names or values. Success emits none.
CTX_REASONS=(
 "ctx_frame_hold","ctx_json_hold","ctx_shape_hold","ctx_strings_hold","ctx_default_collation_hold","ctx_dropped_objects_hold","ctx_relation_directory_hold","ctx_relation_oid_set_hold","ctx_objects_identity_hold","ctx_items_identity_hold","ctx_function_directory_hold","ctx_function_oid_set_hold","ctx_operator_directory_hold","ctx_internal_hold",
)+tuple("ctx_rel%d_%s_hold"%(i,k)for i in range(4)for k in (
 "shape","name","oid","kind","columns","column_shape","column_position","column_name","column_type","column_typmod","column_collation","column_dropped","column_duplicates","referenced_set","referenced_type","referenced_typmod","referenced_collation"
))+tuple("ctx_fn%d_%s_hold"%(i,k)for i in range(6)for k in (
 "shape","order","oid","identity","return","args","setret","kind"
))+tuple("ctx_op%d_%s_hold"%(i,k)for i in range(5)for k in (
 "shape","order","identity","function","left","right","result"
))
ck(len(set(CTX_REASONS))==len(CTX_REASONS))
def quiet(_reason):pass
def _parse_context(raw,uid_oid,staff_oid,folder_oid,objects_oid,items_oid,emit):
    def require(ok,reason):
        ck(reason in CTX_REASONS)
        if ok is not True:
            emit(reason);ck(False)
    # Call the identical original frame/parser first; classify only a
    # rejected input, not a new representation or acceptance alternative.
    try:a=p.frame(raw,CAT_CAP)
    except Exception:
        good=type(raw)is bytes and 1<len(raw)<CAT_CAP and raw.endswith(b"\n")and raw.count(b"\n")==1
        emit("ctx_json_hold" if good else "ctx_frame_hold");raise
    require(type(a)is list and len(a)==6,"ctx_shape_hold")
    require(a[0]=="on","ctx_strings_hold");require(a[1]==COLL,"ctx_default_collation_hold");require(a[5]==[13],"ctx_dropped_objects_hold")
    require(type(a[2])is list and len(a[2])==4,"ctx_relation_directory_hold");rels={}
    for i,(v,alias) in enumerate(zip(a[2],sorted(q.NAMES))):
        def rel(ok,k):require(ok,"ctx_rel%d_%s_hold"%(i,k))
        rel(type(v)is list and len(v)==5,"shape")
        rel(v[0]==alias and v[3]==q.NAMES[alias][1],"name")
        rel(prior.oid(v[1]),"oid");rel(v[2]=="r","kind")
        rel(type(v[4])is list and 1<=len(v[4])<=256,"columns")
        cols=[]
        for att,row in enumerate(v[4],1):
            rel(type(row)is list and len(row)==7,"column_shape")
            rel(type(row[0])is int and row[0]==att,"column_position")
            rel(type(row[1])is str and len(row[1])>0,"column_name")
            rel(prior.oid(row[2]) and type(row[3])is str and len(row[3])>0,"column_type")
            rel(type(row[4])is int,"column_typmod")
            rel(type(row[5])is int and 0<=row[5]<=4294967295,"column_collation")
            rel(row[6]is False,"column_dropped")
            cols.append(evo.Col(*row[:6]))
        rel(len({c.name for c in cols})==len(cols),"column_duplicates")
        rel({c.name for c in cols if c.name in q.REFS}==q.COLS[alias],"referenced_set")
        for c in cols:
            if c.name in q.REFS:
                want=TYPES[c.name]
                rel(c.typ==want,"referenced_type");rel(c.typmod==-1,"referenced_typmod");rel(c.coll==(COLL if want==TEXT else 0),"referenced_collation")
        rels[alias]=evo.Rel(v[1],v[3],tuple(cols))
    require(len({v.oid for v in rels.values()})==4,"ctx_relation_oid_set_hold")
    require(rels["objects"].oid==objects_oid,"ctx_objects_identity_hold");require(rels["i"].oid==items_oid,"ctx_items_identity_hold")
    require(type(a[3])is list and len(a[3])==len(FNS),"ctx_function_directory_hold");functions={}
    for i,(v,(_,name,fixed,args,result))in enumerate(zip(a[3],FNS)):
        def fn(ok,k):require(ok,"ctx_fn%d_%s_hold"%(i,k))
        expect=(uid_oid,staff_oid,folder_oid)[i]if fixed is None else fixed
        fn(type(v)is list and len(v)==6,"shape");fn(type(v[0])is int and v[0]==i,"order")
        fn(prior.oid(v[1]),"oid");fn(v[1]==expect,"identity");fn(v[2]==result,"return");fn(v[3]==list(args),"args");fn(v[4]is False,"setret");fn(v[5]=="f","kind")
        functions[v[1]]=(name,args,result)
    require(len(functions)==len(FNS),"ctx_function_oid_set_hold")
    require(type(a[4])is list and len(a[4])==len(OPS),"ctx_operator_directory_hold");operators={}
    for i,(v,(_,name,oid,func,arg,result))in enumerate(zip(a[4],OPS)):
        def op(ok,k):require(ok,"ctx_op%d_%s_hold"%(i,k))
        op(type(v)is list and len(v)==6,"shape")
        # Exactly original list equality, split into its six scalar equality
        # checks. No new tolerance, coercion, or typed union.
        for j,(key,want)in enumerate(zip(("order","identity","function","left","right","result"),(i,oid,func,arg,arg,result))):op(v[j]==want,key)
        operators[oid]=(name,func,arg,result)
    return Context(rels,functions,operators)
def parse_context(raw,uid_oid,staff_oid,folder_oid,objects_oid,items_oid,emit=quiet):
    emitted=False
    def mark(reason):
        nonlocal emitted
        ck(reason in CTX_REASONS and not emitted);emitted=True;emit(reason)
    try:return _parse_context(raw,uid_oid,staff_oid,folder_oid,objects_oid,items_oid,mark)
    except Exception:
        if not emitted:mark('ctx_internal_hold')
        raise
def attrs(rel,names):
    out={x.name:x.attnum for x in rel.cols if x.name in names};ck(set(out)==set(names));return tuple(out.values())
def fold(kind,items):
    ck(len(items)>=2);out=items[0]
    for a in items[1:]:out=q.bool_node(kind,out,a)
    return out
def check_fields(n,tag,want):
    d=evo.fields(n,tag);ck(d==want)
def start_fields(n,tag,keys):
    d=evo.fields(n,tag);ck(set(d)==set(keys.split()));return d
def const(n):
    ck(isinstance(n,p.Node)and n.tag=="CONST" and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    d={k:p.field(n,k)for k in p.fieldset(n)-{"constvalue"}}
    ck(d["consttypmod"]=="-1"and d["location"]=="@source-offset")
    raw=tuple(v for k,v in n.fields if k==":constvalue");ck(len(raw)==1);raw=raw[0]
    if d["consttype"]==str(UUID):
        ck(d["constcollid"]=="0"and d["constlen"]=="16"and d["constbyval"]=="false"and d["constisnull"]=="true"and raw==("<>",));return (("null",),UUID)
    ck(d["constisnull"]=="false"and len(raw)==2 and isinstance(raw[1],p.Group)and raw[1].bracket=="[")
    vals=raw[1].values;ck(all(type(x)is str and x==str(int(x))and -128<=int(x)<=127 for x in vals))
    b=bytes(int(x)%256 for x in vals)
    if d["consttype"]==str(INT):
        ck(d["constcollid"]=="0"and d["constlen"]=="4"and d["constbyval"]=="true"and raw[0]=="4"and len(b)==8)
        v=int.from_bytes(b,"little",signed=True);ck(v in (1,2));return (q.num(v),INT)
    # textin constructs ordinary 4-byte varlena text, not short packed tuple.
    ck(d["consttype"]==str(TEXT)and d["constcollid"]==str(COLL)and d["constlen"]=="-1"and d["constbyval"]=="false")
    ck(len(b)>4 and raw[0]==str(len(b))and int.from_bytes(b[:4],"little")==len(b)<<2)
    text=b[4:].decode("UTF8");ck(text in q.LITERALS);return q.literal(text),TEXT
def has_sublink(x):
    if type(x)is not tuple:return False
    if x and x[0] in ("scalar","exists"):return True
    return any(has_sublink(v)for v in x[1:]if type(v)is tuple)
QUERY_FLAGS=("hasAggs","hasWindowFuncs","hasTargetSRFs","hasSubLinks","hasDistinctOn","hasRecursive","hasModifyingCTE","hasForUpdate","hasRowSecurity","isReturn","groupDistinct")
QUERY_EMPTIES=("utilityStmt","cteList","mergeActionList","mergeJoinCondition","onConflict","returningList","groupClause","groupingSets","havingQual","windowClause","distinctClause","sortClause","limitOffset","limitCount","rowMarks","setOperations","constraintDeps","withCheckOptions")
QUERY_FIXED={"commandType":"1","querySource":"0","resultRelation":"0","mergeTargetRelation":"0","override":"0","limitOption":"0","canSetTag":"true"}
def sublink(n,ctx,scope,kind):
    d=start_fields(n,"SUBLINK","subLinkType subLinkId testexpr operName subselect location")
    ck(d["subLinkType"]in("0","4")and d["subLinkId"]=="0"and d["testexpr"]=="<>"and d["operName"]=="<>"and d["location"]=="@source-offset")
    z=evo.fields(d["subselect"],"QUERY");ck(set(z)==set(QUERY_FLAGS)|set(QUERY_EMPTIES)|set(QUERY_FIXED)|{"jointree","rtable","rteperminfos","targetList","stmt_location","stmt_len"})
    ck(all(z[k]==v for k,v in QUERY_FIXED.items())and all(z[k]=="<>"for k in QUERY_EMPTIES)and all(z[k]=="false"for k in QUERY_FLAGS if k!="hasSubLinks"))
    ck(z["stmt_location"]=="@source-offset"and z["stmt_len"]=="@source-offset")
    j=start_fields(z["jointree"],"FROMEXPR","fromlist quals")
    t=start_fields(p.one_list(z["targetList"]),"TARGETENTRY","expr resno resname ressortgroupref resorigtbl resorigcol resjunk")
    ck(all(t[k]==v for k,v in {"resno":"1","ressortgroupref":"0","resorigtbl":"0","resorigcol":"0","resjunk":"false"}.items()))
    if d["subLinkType"]=="4":
        ck(z["rtable"]=="<>"and z["rteperminfos"]=="<>"and j["fromlist"]=="<>"and j["quals"]=="<>"and z["hasSubLinks"]=="false")
        a,typ=project(t["expr"],ctx,scope+(None,),kind)
        ck((a,typ,t["resname"])in ((q.call("auth.uid"),UUID,"uid"),(q.call("public.is_staff",q.call("auth.uid")),BOOL,"is_staff")))
        return q.scalar(a),typ
    rte=p.one_list(z["rtable"]);perm=p.one_list(z["rteperminfos"])
    alias_node=p.field(rte,"alias");alias=p.field(alias_node,"aliasname");ck(alias in ("i","m","v")and alias not in scope)
    ck(alias=="i"if scope==("objects",)else scope==("objects","i")and alias in("m","v")and kind=="read")
    rel=ctx.rels[alias];evo.relation(rte,rel,1,alias,len(rel.cols),True)
    required={"i":("id","status")if kind=="read"else("id","user_id","status"),"m":("item_id","image_url"),"v":("item_id","video_url","thumbnail_url")}
    evo.permission(perm,rel,attrs(rel,required[alias]));evo.ref(p.one_list(j["fromlist"]),1)
    ck(t["resname"]=="?column?"and const(t["expr"])==(q.num(1),INT))
    a,typ=project(j["quals"],ctx,scope+(alias,),kind)
    ck(typ==BOOL and z["hasSubLinks"]==str(has_sublink(a)).lower())
    return q.exists(alias,a),BOOL
def project(n,ctx,scope,kind):
    ck(isinstance(n,p.Node));tag=n.tag
    if tag=="CONST":return const(n)
    if tag=="VAR":
        level=int(p.field(n,"varlevelsup"));ck(0<=level<len(scope))
        alias=scope[-1-level];ck(alias in ctx.rels);rel=ctx.rels[alias]
        att=int(p.field(n,"varattno"));ck(1<=att<=len(rel.cols));col=rel.cols[att-1]
        ck(col.name in q.COLS[alias]);evo.var(n,1,col,level)
        return q.col(alias,col.name),col.typ
    if tag=="SUBLINK":return sublink(n,ctx,scope,kind)
    if tag=="BOOLEXPR":
        d=start_fields(n,tag,"boolop args location");ck(d["boolop"]in ("and","or")and d["location"]=="@source-offset")
        args=[project(x,ctx,scope,kind)for x in evo.listof(d["args"])]
        ck(all(typ==BOOL for _,typ in args));return fold(d["boolop"],[x for x,_ in args]),BOOL
    if tag=="FUNCEXPR":
        d=start_fields(n,tag,"funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
        name,args,result=ctx.functions[int(d["funcid"])]
        vs=[]if d["args"]=="<>"else[project(v,ctx,scope,kind)for v in evo.listof(d["args"])]
        ck(tuple(t for _,t in vs)==args and d["funcresulttype"]==str(result)and d["funcretset"]=="false"and d["funcvariadic"]=="false"and d["funcformat"]=="0"and d["location"]=="@source-offset")
        ck(d["funccollid"]==str(COLL if result in(TEXT,TEXT_ARRAY)else 0)and d["inputcollid"]==str(COLL if TEXT in args else 0))
        return q.call(name,*(x for x,_ in vs)),result
    if tag in ("OPEXPR","SCALARARRAYOPEXPR"):
        keys="opno opfuncid args location inputcollid "+("opresulttype opretset opcollid"if tag=="OPEXPR"else"hashfuncid negfuncid useOr")
        d=start_fields(n,tag,keys);name,func,arg,result=ctx.operators[int(d["opno"])]
        ck(d["opfuncid"]==str(func)and d["inputcollid"]==str(COLL if arg==TEXT else 0)and d["location"]=="@source-offset")
        a,b=evo.listof(d["args"]);x,t=project(a,ctx,scope,kind);ck(t==arg)
        if tag=="OPEXPR":
            y,u=project(b,ctx,scope,kind);ck(u==arg and d["opresulttype"]==str(result)and d["opretset"]=="false"and d["opcollid"]==str(COLL if result==TEXT else 0));return (name,x,y),result
        ck(arg==TEXT and result==BOOL and d["hashfuncid"]==d["negfuncid"]=="0"and (name,d["useOr"])in (("=","true"),("<>","false")))
        v=start_fields(b,"ARRAYEXPR","array_typeid array_collid element_typeid elements multidims location")
        ck({k:x for k,x in v.items()if k!="elements"}=={"array_typeid":str(TEXT_ARRAY),"array_collid":str(COLL),"element_typeid":str(TEXT),"multidims":"false","location":"@source-offset"})
        vals=[const(c)for c in evo.listof(v["elements"])];ck(len(vals)==2 and all(t==TEXT for _,t in vals))
        return ("in"if name=="="else"notin",x,tuple(x for x,_ in vals)),BOOL
    if tag=="COERCEVIAIO":
        d=start_fields(n,tag,"arg resulttype resultcollid coerceformat location")
        a,at=project(d["arg"],ctx,scope,kind);rt=int(d["resulttype"])
        ck((at,rt)in ((UUID,TEXT),(TEXT,UUID))and d["resultcollid"]==str(COLL if rt==TEXT else 0)and d["coerceformat"]=="1"and d["location"]=="@source-offset")
        return q.cast(a,"text"if rt==TEXT else"uuid"),rt
    if tag=="SUBSCRIPTINGREF":
        d=start_fields(n,tag,"refcontainertype refelemtype refrestype reftypmod refcollid refupperindexpr reflowerindexpr refexpr refassgnexpr")
        ck({k:v for k,v in d.items()if k not in ("refupperindexpr","refexpr")}=={"refcontainertype":str(TEXT_ARRAY),"refelemtype":str(TEXT),"refrestype":str(TEXT),"reftypmod":"-1","refcollid":str(COLL),"reflowerindexpr":"<>","refassgnexpr":"<>"})
        a,typ=project(d["refexpr"],ctx,scope,kind);ck(typ==TEXT_ARRAY and const(p.one_list(d["refupperindexpr"]))==(q.num(1),INT));return ("subscript",a,1),TEXT
    if tag=="CASEEXPR":
        d=start_fields(n,tag,"casetype casecollid arg args defresult location")
        ck(d["casetype"]==str(UUID)and d["casecollid"]=="0"and d["arg"]=="<>"and d["location"]=="@source-offset"and const(d["defresult"])==(("null",),UUID))
        w=start_fields(p.one_list(d["args"]),"CASEWHEN","expr result location");ck(w["location"]=="@source-offset")
        a,t=project(w["expr"],ctx,scope,kind);b,u=project(w["result"],ctx,scope,kind);ck(t==BOOL and u==UUID);return ("case",a,b),UUID
    ck(False)
def exact(tree,kind,ctx):
    ck(kind in ("read","write")and isinstance(ctx,Context))
    return project(tree,ctx,("objects",),kind)==((q.READ if kind=="read"else q.WRITE),BOOL)
