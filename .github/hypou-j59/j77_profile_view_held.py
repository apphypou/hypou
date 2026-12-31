"""Held raw rewrite-action proof for public.public_profiles #188–199.
Requires independently reviewed relation/column/OID/effective ACL frames and
same-session stock pg_operator/pg_proc verification. The PG17.12 view parser
stores its parsed Query in DefineQueryRewrite; no evaluation or view SELECT.
Capture pg_rewrite ev_action::text and exact deparse separately. Source-only.
"""
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j77_items_policy_held as ip
ck=evo.ck
COLS=("id","user_id","display_name","avatar_url","bio","location","created_at","updated_at","onboarding_completed")
TYPES=(2950,2950,25,25,25,25,1184,1184,16)
OPS={"eq":(98,67,16),"like":(1209,850,16),"concat":(654,1258,25)}
def literal(n,want):
    ck(type(n)is p.Node and n.tag=="CONST")
    keys={"consttype":"25","consttypmod":"-1","constcollid":"100","constlen":"-1","constbyval":"false","constisnull":"true"if want is None else"false","location":"@source-offset"}
    ck(p.fieldset(n)==set(keys)|{"constvalue"}and all(p.field(n,k)==v for k,v in keys.items()))
    vals=tuple(v for k,v in n.fields if k==":constvalue")
    if want is None:ck(vals==(("<>",),));return
    v=want.encode("ascii");b=((len(v)+4)<<2).to_bytes(4,"little")+v
    ck(vals==((str(len(b)),p.Group("[",tuple(str(x if x<128 else x-256)for x in b))),))
def op(n,kind):
    no,fun,result=OPS[kind];d=raw.start_fields(n,"OPEXPR","opno opfuncid opresulttype opretset opcollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":str(no),"opfuncid":str(fun),"opresulttype":str(result),"opretset":"false","opcollid":"100"if result==25 else"0","inputcollid":"100","location":"@source-offset"})
    x,y=evo.listof(d["args"]);return x,y
def fn_rtrim(n):
    d=raw.start_fields(n,"FUNCEXPR","funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"funcid":"876","funcresulttype":"25","funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":"100","inputcollid":"100","location":"@source-offset"})
    x,y=evo.listof(d["args"]);return x,y
def qshape(n,rel,has,selected):
    z=evo.fields(n,"QUERY")
    ck(set(z)==set(raw.QUERY_FLAGS)|set(raw.QUERY_EMPTIES)|set(raw.QUERY_FIXED)|{"jointree","rtable","rteperminfos","targetList","stmt_location","stmt_len"})
    ck(all(z[k]==v for k,v in raw.QUERY_FIXED.items())and all(z[k]=="<>"for k in raw.QUERY_EMPTIES)and all(z[k]==("true"if has and k=="hasSubLinks"else"false")for k in raw.QUERY_FLAGS)and z["stmt_location"]==z["stmt_len"]=="@source-offset")
    evo.relation(p.one_list(z["rtable"]),rel,1,rel.name,len(rel.cols),False)
    evo.permission(p.one_list(z["rteperminfos"]),rel,selected)
    j=raw.start_fields(z["jointree"],"FROMEXPR","fromlist quals");evo.ref(p.one_list(j["fromlist"]),1)
    return j["quals"],evo.listof(z["targetList"])
def target(n,index,name,oid,att):
    t=raw.start_fields(n,"TARGETENTRY","expr resno resname ressortgroupref resorigtbl resorigcol resjunk")
    ck({k:v for k,v in t.items()if k!="expr"}=={"resno":str(index),"resname":name,"ressortgroupref":"0","resorigtbl":str(oid),"resorigcol":str(att),"resjunk":"false"})
    return t["expr"]
def sub(n,settings):
    d=raw.start_fields(n,"SUBLINK","subLinkType subLinkId testexpr operName subselect location")
    ck({k:v for k,v in d.items()if k!="subselect"}=={"subLinkType":"4","subLinkId":"0","testexpr":"<>","operName":"<>","location":"@source-offset"})
    qual,ts=qshape(d["subselect"],settings,False,(1,2));t,=ts
    a,b=op(qual,"eq");evo.var(a,1,settings.cols[0]);literal(b,"storage_public_origin")
    a,b=op(target(t,1,"?column?",0,0),"concat");literal(b,"/storage/v1/object/public/avatars/")
    a,b=fn_rtrim(a);evo.var(a,1,settings.cols[1]);literal(b,"/")
def masked(n,rel,settings):
    d=raw.start_fields(n,"CASEEXPR","casetype casecollid arg args defresult location")
    ck(d["casetype"]=="25"and d["casecollid"]=="100"and d["arg"]=="<>"and d["location"]=="@source-offset")
    literal(d["defresult"],None)
    w=raw.start_fields(p.one_list(d["args"]),"CASEWHEN","expr result location");ck(w["location"]=="@source-offset")
    evo.var(w["result"],1,rel.cols[3]);a,b=op(w["expr"],"like");evo.var(a,1,rel.cols[3]);a,b=op(b,"concat");literal(b,"%");sub(a,settings)
def relation(rel,name,cols,types):
    ck(type(rel)is evo.Rel and rel.name==name and evo.oid(rel.oid)and len(rel.cols)==len(cols))
    for j,(c,n,t)in enumerate(zip(rel.cols,cols,types),1):
        ck((c.attnum,c.name,c.typ,c.typmod,c.coll)==(j,n,t,-1,100 if t==25 else 0))
def parse(stage,action,directory,settings,uid,blocked):
    ck(type(stage)is int and 188<=stage<=199 and type(action)is str and 24<len(action.encode())<=131072 and action.startswith("({QUERY ")and action.endswith("})"))
    # Strip the sole enclosing action list, not arbitrary parens or whitespace.
    # The inner exact parser rejects trailing or multiple action nodes.
    q=p.parse_node(action[1:-1])
    relation(directory,"profile_directory",COLS,TYPES)
    relation(settings,"runtime_settings",("name","value"),(25,25))
    ck(directory.oid!=settings.oid and evo.oid(uid))
    qual,targets=qshape(q,directory,stage>=189,tuple(range(1,10)));ck(len(targets)==9)
    for j,c in enumerate(directory.cols,1):
        masked_case=stage>=189 and j==4
        n=target(targets[j-1],j,c.name,0 if masked_case else directory.oid,0 if masked_case else j)
        if masked_case:masked(n,directory,settings)
        else:evo.var(n,1,c)
    if stage==188:
        ck(blocked is None and qual=="<>")
        return ("profile_directory",COLS,"direct-columns","no-filter")
    ck(evo.oid(blocked)and blocked!=uid);call,=ip.boolean(qual,"not",1);ip.block_call(call,uid,blocked,directory.cols[1])
    return ("profile_directory",COLS,("CASE-LIKE-THEN-ELSE","avatar_url",("scalar-runtime_settings","value","name","storage_public_origin","rtrim-/"),"/storage/v1/object/public/avatars/","%","NULL"),("NOT","private.users_blocked","auth.uid()","profile_directory.user_id"))
def run(*args):raise ValueError("HELD rewrite parser; no SQL or actual188")
