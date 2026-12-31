"""HELD #172–175 exact metadata-only helper; requires actual171.
No provider/worker/client invocation; no external access or production.
"""
from dataclasses import dataclass
import j61_control as old
import j61_shape as shape
import j63_meta as prior
import j66_capture as c66
import j62_policy as p
import j62_rte_evolution as evo
import j68_predicates as q
import j68_raw as raw
ck=prior.ck
STAGES=(171,172,173,174,175)
ORDINALS=STAGES[1:]
KINDS=("moderation","wishlist","push","account_deletion","chat_media_cleanup")
JOBS="background_jobs_kind_check"
# onset,name,types,argument names,argument types,result,language,volatility,
# search_path,default count,default deparse,old-body,new-body,explicit ACL.
FUNS=(
 (171,"can_access_private_chat_media","text,boolean",("p_name","p_require_owner"),("text","boolean"),"boolean","plpgsql","s","public, storage",1,"false","9b435c1eec73aeb512df617486eea3cb10f98f74c954a07653dbfd97b8d34fbf","c83730d5d31b38f5a74231fbfa00ad266fb6c533fe9586e7a2048c544d91c6f7",shape.AUTH),
 (171,"soft_delete_message","uuid",("p_message_id",),("uuid",),"void","plpgsql","v","public",0,None,"26dfd9f6f670b5d8632eea0d2fd42f3ea2cad978b95caf67a2f70efe12ac4ad2","c665c5922950316267a1e3af439c3502c3fb2659f6fcadf2ae87c53131e5e3eb",shape.AUTH),
 (173,"can_cleanup_item_image_upload","text",("p_path",),("text",),"boolean","sql","s","public, pg_temp",0,None,None,"071168b398f556ae9ded8fe19f5ce85d97c34eb7dff60ce050d5bf6060aeae32",shape.AUTH),
 (174,"release_deleted_trade_inventory","",(),(),"trigger","plpgsql","v","public",0,None,None,"4eda8c5b26e7be2a518a03a15d0efa5edbf04b27d72a5fb7cba9dc4eec4f5a47",shape.OWN),
 (175,"can_cleanup_item_video_upload","text",("p_path",),("text",),"boolean","sql","s","public, pg_temp",0,None,None,"61a1e35b6810c45be3c073e2a9ae94fad5baf8134f807970b6a3466eb181cdc7",shape.AUTH),
)
POLICIES=(
 (173,"Owners can remove unreferenced item image uploads","item-images","can_cleanup_item_image_upload"),
 (175,"Owners can remove unreferenced item video uploads","item-videos","can_cleanup_item_video_upload"),
)
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def kinds(stage):stage_ok(stage);return KINDS[:4]if stage==171 else KINDS
def functions(stage):stage_ok(stage);return tuple(v for v in FUNS if stage>=v[0])
def policies(stage):stage_ok(stage);return tuple(v for v in POLICIES if stage>=v[0])
def signature(v):return v[1]+"("+v[2]+")"
def body(v,stage):return v[11]if stage==171 else v[12]
def once(s,a,b):ck(type(s)is str and s.count(a)==1);return s.replace(a,b)
def function_gate(v):
    _,n,args,names,inputs,ret,lang,vol,path,defaults,*_=v
    sig=signature(v);s=c66.function_shape(sig,names,inputs,ret,False,lang,vol,defaults)
    if path!="public":s=once(s,"p.proconfig=ARRAY['search_path=public']::text[]","p.proconfig=ARRAY["+shape.lit("search_path="+path)+"]::text[]")
    if not inputs:
        s=once(s,"p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL")
        s=once(s,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector")
    return s
def function_gates(stage):
    stage_ok(stage);out=[]
    for v in FUNS:
        exists=stage>=v[0];sig=signature(v)
        out.append("(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname="+shape.lit(v[1])+")="+str(int(exists)))
        if not exists:out.append("to_regprocedure("+shape.lit("public."+sig)+") IS NULL");continue
        out.extend((function_gate(v),shape.exact_function_acl(sig,v[13])))
        if v[13]==shape.AUTH:out.extend(c66.rpc_effective(sig))
        else:
            ck(v[13]==shape.OWN);gate=prior.effective("notify_push(uuid,text,text,jsonb)",True);base=shape.lit("public.notify_push(uuid,text,text,jsonb)")
            ck(gate.count(base)==4);out.append(gate.replace(base,shape.lit("public."+sig)))
    return tuple(out)
def jobs_gate(stage):
    stage_ok(stage)
    return ("current_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
      "NOT EXISTS(SELECT 1 FROM public.background_jobs)",
      shape.check_in("background_jobs",JOBS,"kind",kinds(stage)),
      "EXISTS(SELECT 1 FROM pg_class c WHERE c.oid='public.background_jobs'::regclass AND c.relowner='postgres'::regrole AND c.relkind='r' AND c.relrowsecurity AND NOT c.relforcerowsecurity)",
      "NOT EXISTS(SELECT 1 FROM pg_constraint c JOIN pg_depend d ON d.refclassid='pg_constraint'::regclass AND d.refobjid=c.oid WHERE c.conrelid='public.background_jobs'::regclass AND c.conname="+shape.lit(JOBS)+")")
JOBS_CAP=32768
JOBS_SQL=b"""SELECT json_build_array(c.oid::bigint,c.conrelid::bigint,c.connamespace::bigint,'public'::regnamespace::oid::bigint,c.contype::text,c.convalidated,c.condeferrable,c.condeferred,c.conislocal,c.coninhcount,c.connoinherit,c.conkey,
 a.attnum,a.atttypid::bigint,a.atttypmod,a.attcollation::bigint,a.attisdropped,c.conbin::text,
 encode(sha256(convert_to((to_jsonb(c)-'oid'-'conbin')::text,'UTF8')),'hex'),
 (SELECT count(*) FROM pg_depend d WHERE d.refclassid='pg_constraint'::regclass AND d.refobjid=c.oid))::text
 FROM pg_constraint c JOIN pg_attribute a ON a.attrelid=c.conrelid AND a.attname='kind' AND a.attnum>0
 WHERE c.conrelid='public.background_jobs'::regclass AND c.conname='background_jobs_kind_check';
"""
def text_const(n,want):
    ck(want in KINDS and isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    expect={"consttype":"25","consttypmod":"-1","constcollid":"100","constlen":"-1","constbyval":"false","constisnull":"false","location":"@source-offset"}
    ck(all(p.field(n,k)==v for k,v in expect.items()))
    cv=tuple(v for k,v in n.fields if k==":constvalue");b=want.encode("utf8");size=len(b)+4;encoded=((size<<2).to_bytes(4,"little")+b)
    ck(len(cv)==1 and len(cv[0])==2 and cv[0][0]==str(size) and isinstance(cv[0][1],p.Group)and cv[0][1].bracket=="[")
    ck(cv[0][1].values==tuple(str(x if x<128 else x-256)for x in encoded))
def kind_ast(n,stage):
    d=raw.start_fields(n,"SCALARARRAYOPEXPR","opno opfuncid hashfuncid negfuncid useOr inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":"98","opfuncid":"67","hashfuncid":"0","negfuncid":"0","useOr":"true","inputcollid":"100","location":"@source-offset"})
    a,b=evo.listof(d["args"]);evo.var(a,1,evo.Col(2,"kind",25,"text",-1,100))
    d=raw.start_fields(b,"ARRAYEXPR","array_typeid array_collid element_typeid elements multidims location")
    ck({k:v for k,v in d.items()if k!="elements"}=={"array_typeid":"1009","array_collid":"100","element_typeid":"25","multidims":"false","location":"@source-offset"})
    els=evo.listof(d["elements"]);want=kinds(stage);ck(len(els)==len(want))
    for n,v in zip(els,want):text_const(n,v)
    return True
def parse_jobs(b,stage):
    stage_ok(stage);x=p.frame(b,JOBS_CAP)
    ck(type(x)is list and len(x)==20 and all(prior.oid(v)for v in x[:4])and x[2]==x[3]and x[4]=="c"and x[5]is True and x[6]is False and x[7]is False and x[8]is True and type(x[9])is int and x[9]==0 and x[10]is False)
    ck(type(x[11])is list and len(x[11])==1 and type(x[11][0])is int and x[11][0]==2 and type(x[12])is int and x[12]==2 and type(x[13])is int and x[13]==25 and type(x[14])is int and x[14]==-1 and type(x[15])is int and x[15]==100 and x[16]is False)
    ck(type(x[17])is str and bool(x[17])and prior.digest(x[18])and type(x[19])is int and x[19]==0)
    ck(kind_ast(p.parse_node(x[17]),stage)is True)
    return (x[0],x[1],x[2],x[17],x[18])
TARGET_CAP=12288
def targets_sql(stage):
    vals=",".join("("+str(i)+","+shape.lit("public."+signature(v))+")"for i,v in enumerate(functions(stage)))
    return ("WITH want(i,sig) AS (VALUES "+vals+"), f AS (SELECT w.i,p.* FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
       "SELECT json_agg(json_build_array(f.i,f.oid::bigint,f.prosecdef,encode(sha256(convert_to(f.prosrc,'UTF8')),'hex'),encode(sha256(convert_to((to_jsonb(f)-'i'-'oid'-'prosrc'-'proargdefaults')::text,'UTF8')),'hex'),pg_get_expr(f.proargdefaults,0,true)) ORDER BY f.i)::text FROM f;\n").encode()
def parse_targets(b,stage):
    want=functions(stage);rows=p.frame(b,TARGET_CAP);ck(type(rows)is list and len(rows)==len(want));out={}
    for i,(x,v)in enumerate(zip(rows,want)):
        ck(type(x)is list and len(x)==6 and type(x[0])is int and x[0]==i and prior.oid(x[1])and x[2]is True and x[3]==body(v,stage)and prior.digest(x[4])and x[5]==v[10])
        out[v[1]]=(x[1],x[3],x[4],x[5])
    ck(len({v[0]for v in out.values()})==len(out));return out
POLICY_CAP=16384
POLICY_SQL=("SELECT coalesce(json_agg(json_build_array(p.polname::text,p.oid::bigint,pg_get_expr(p.polqual,p.polrelid,true),pg_get_expr(p.polwithcheck,p.polrelid,true)) ORDER BY p.polname COLLATE \"C\"),'[]'::json)::text FROM pg_policy p WHERE p.polrelid='storage.objects'::regclass AND p.polname IN ("+",".join(shape.lit(v[1])for v in POLICIES)+");\n").encode()
class CleanupParser(q.Parser):
    # Local exact extra call; never mutate old q.FUNCTIONS or accept generic functions.
    def __init__(self,s,fn):
        ck(fn in {v[3]for v in POLICIES});super().__init__(s);self.fn=fn
    def atom(self,scopes):
        if self.t[self.i:self.i+4]==("public",".",self.fn,"("):
            self.i+=4;x=self.expr(scopes);self.take(")");ck(x==q.col("objects","name"))
            return q.call("public."+self.fn,x)
        return super().atom(scopes)
def policy_tree(bucket,fn):return q.AND(q.eq(q.col("objects","bucket_id"),q.literal(bucket)),q.call("public."+fn,q.col("objects","name")))
def policy_bindings(frame):
    h=frame.inherited[1];b=h[0];core=b[1]
    pol=core[1][0][0][1];role=core[3][2];rel=core[3][1];ctx=h[1]
    ck(type(pol)is dict and prior.oid(role)and prior.oid(rel)and isinstance(ctx,raw.Context)and ctx.rels["objects"].oid==rel);return pol,role,rel,ctx
def parse_policies(b,stage,frame,targets):
    rows=p.frame(b,POLICY_CAP);want=policies(stage);ck(type(rows)is list and len(rows)==len(want))
    pol,role,rel,ctx=policy_bindings(frame)
    keys={("storage","objects",v[1])for v in POLICIES};wanted={("storage","objects",v[1])for v in want}
    ck(set(pol)&keys==wanted)
    funcs=dict(ctx.functions);ids=[]
    for _,_,_,fn in want:
        oid=targets[fn][0];ck(prior.oid(oid)and oid not in funcs)
        funcs[oid]=("public."+fn,(25,),16);ids.append(oid)
    ck(len(set(ids))==len(ids));extra=raw.Context(ctx.rels,funcs,ctx.operators)
    out={}
    for row,(_,name,bucket,fn)in zip(rows,want):
        key=("storage","objects",name);v=pol[key]
        ck(type(row)is list and len(row)==4 and row[0]==name and prior.oid(row[1])and type(row[2])is str and row[3]is None)
        ck(type(v)is tuple and len(v)==9 and v[0]==row[1]and v[1]==rel and v[2]=="d"and v[3]is True and v[4]==[role]and type(v[5])is str and v[6]is None and v[7]is not None and v[8]is None)
        expected=policy_tree(bucket,fn)
        ck(CleanupParser(row[2],fn).parse()==expected and raw.project(v[7],extra,("objects",),"read")== (expected,16))
        out[name]=(row[1],rel,role,v[5],v[7])
    ck(len({v[0]for v in out.values()})==len(out));return out
TRIGGER="release_deleted_trade_inventory"
TRIGGER_CAP=4096
TRIGGER_SQL=b"""SELECT coalesce(json_agg(json_build_array(t.oid::bigint,t.tgrelid::bigint,t.tgfoid::bigint,t.tgtype,t.tgenabled::text,t.tgisinternal,t.tgattr::smallint[],t.tgqual IS NULL,t.tgparentid::bigint,t.tgconstrrelid::bigint,t.tgconstrindid::bigint,t.tgconstraint::bigint,t.tgdeferrable,t.tginitdeferred,t.tgnargs,t.tgargs=decode('','hex'),t.tgoldtable IS NULL,t.tgnewtable IS NULL,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex')) ORDER BY t.oid),'[]'::json)::text FROM pg_trigger t WHERE t.tgrelid='public.matches'::regclass AND t.tgname='release_deleted_trade_inventory';\n"""
def parse_trigger(b,stage,frame,targets):
    stage_ok(stage);rows=p.frame(b,TRIGGER_CAP);ck(type(rows)is list and len(rows)==int(stage>=174))
    if stage<174:return ()
    x=rows[0];match=frame.inherited[4];fn=targets[TRIGGER][0]
    ck(type(x)is list and len(x)==19 and prior.oid(x[0])and type(x[1])is int and x[1]==match and type(x[2])is int and x[2]==fn and type(x[3])is int and x[3]==11 and x[4]=="O"and x[5]is False and x[6]==[]and x[7]is True and all(type(v)is int and v==0 for v in x[8:12])and x[12]is False and x[13]is False and type(x[14])is int and x[14]==0 and all(v is True for v in x[15:18])and prior.digest(x[18]))
    return (x[0],match,fn,x[18])
@dataclass(frozen=True)
class Receipt:
    stage:int
    jobs:tuple
    targets:dict
    policies:dict
    trigger:tuple
def labels(stage):stage_ok(stage);return ("j72_jobs_gate","j72_jobs_raw","j72_function_gates","j72_targets","j72_policies","j72_trigger")
def capture(s,stage,prior71Frame,emit):
    stage_ok(stage);s.write(old.SCOPE)
    emit("j72_jobs_gate");old.scalar(s,prior.bool_sql(jobs_gate(stage)))
    emit("j72_jobs_raw");s.write(JOBS_SQL);jobs=parse_jobs(s.line(JOBS_CAP),stage)
    emit("j72_function_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j72_targets");s.write(targets_sql(stage));targets=parse_targets(s.line(TARGET_CAP),stage)
    emit("j72_policies");s.write(POLICY_SQL);pol=parse_policies(s.line(POLICY_CAP),stage,prior71Frame,targets)
    emit("j72_trigger");s.write(TRIGGER_SQL);tr=parse_trigger(s.line(TRIGGER_CAP),stage,prior71Frame,targets)
    s.write(old.RESTORE);return Receipt(stage,jobs,targets,pol,tr)
def cleanup_ids(receipt):
    ck(isinstance(receipt,Receipt));want=policies(receipt.stage);ck(set(receipt.policies)=={v[1]for v in want})
    ids=tuple(receipt.policies[v[1]][0]for v in want);ck(all(prior.oid(x)for x in ids)and len(set(ids))==len(ids));return ids
def catalog_sets(i):
    ck(type(i)is int and i in ORDINALS)
    if i==172:return set(),set(),{prior.pub("constraint","background_jobs",JOBS),prior.fn("can_access_private_chat_media","text,boolean"),prior.fn("soft_delete_message","uuid")}
    v=next(v for v in FUNS if v[0]==i);add={prior.fn(v[1],v[2],acl)for acl in(False,True)}
    if i==174:add.add(prior.pub("trigger","matches",TRIGGER))
    else:add.add(("policy","storage","objects",next(v[1]for v in POLICIES if v[0]==i)))
    return add,set(),set()
def delta(i,b,a,oldFunctionOids,oldTriggerOids):
    ck(type(i)is int and i in ORDINALS and isinstance(b,Receipt)and isinstance(a,Receipt)and (b.stage,a.stage)==(i-1,i))
    ck(type(oldFunctionOids)is frozenset and type(oldTriggerOids)is frozenset and all(prior.oid(v)for v in oldFunctionOids|oldTriggerOids))
    if i==172:
        ck(b.jobs[0]!=a.jobs[0] and b.jobs[1:3]==a.jobs[1:3]and b.jobs[3]!=a.jobs[3]and b.jobs[4]==a.jobs[4])
        ck(set(b.targets)==set(a.targets)=={v[1]for v in functions(171)})
        for n,x in b.targets.items():
            y=a.targets[n];ck(x[0]==y[0] and x[1]!=y[1]and x[2:]==y[2:])
    else:
        ck(b.jobs==a.jobs and set(a.targets)-set(b.targets)=={v[1]for v in FUNS if v[0]==i}and set(b.targets)<=set(a.targets)and all(a.targets[n]==x for n,x in b.targets.items()))
        new={a.targets[n][0]for n in set(a.targets)-set(b.targets)}
        ck(len(new)==1 and not(new&({v[0]for v in b.targets.values()}|oldFunctionOids)))
    want={v[1]for v in POLICIES if v[0]==i}
    ck(set(a.policies)-set(b.policies)==want and set(b.policies)<=set(a.policies)and all(a.policies[n]==x for n,x in b.policies.items()))
    ck(not({a.policies[n][0]for n in want}&{v[0]for v in b.policies.values()}))
    if i==174:ck(b.trigger==()and type(a.trigger)is tuple and len(a.trigger)==4 and prior.oid(a.trigger[0])and a.trigger[0]not in oldTriggerOids)
    else:ck(b.trigger==a.trigger)
    ck(cleanup_ids(b)==cleanup_ids(a)[:len(b.policies)])
    return True
