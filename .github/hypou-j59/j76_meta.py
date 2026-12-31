"""HELD #188 exact dormant worker and row trigger metadata only.
No routine invocation, worker scheduling, actual SQL or activation. Hard actual187.
"""
import hashlib
from dataclasses import dataclass
import j61_control as old
import j61_shape as shape
import j63_meta as prior
import j62_policy as p
import j62_rte_evolution as evo
import j66_capture as c66
import j68_raw as raw
import j72_meta as m72
import j73_meta as m73
import j75_capture as prev
import control as j59
ck=prior.ck
STAGES=(187,188)
KINDS=m72.KINDS+("media_cleanup",)
OLD_KIND=shape.check_in("background_jobs",m72.JOBS,"kind",m72.KINDS)
NEW_KIND=shape.check_in("background_jobs",m72.JOBS,"kind",KINDS)
# Exact immutable #188 original/derivative. Only exact transaction wrappers removed.
ORIGINAL=("supabase/migrations/20261022200000_media_cleanup_and_push_eligibility.sql",6204,"3961de64e2e9416132373c23cea6acd0cf4c4f17cabafee810125a5e48cd1b69","9a5fa9f0aa5e8aa1ff6499969666d1679aa7a304")
DERIVATIVE=(6189,"b86d7b7bd0001c3243a86874aa8d7cca87cf8204c45a62364d19b44ea11d82ee")
FUNS=(
 ("push_is_current","uuid,jsonb",("p_user_id","p_data"),("uuid","jsonb"),"boolean","plpgsql","s",shape.OWN,"16286d7194dd8deef5340efc3ab1df5a76a31ffcf26fb66a4ffb31a2841f70cc"),
 ("invalidate_stale_push","",(),(),"trigger","plpgsql","v",m73.USER,"255e42ee8f1ac290a427370b97489eacce5b093002631f00aea4b10399f471d5"),
 ("queue_replaced_media","",(),(),"trigger","plpgsql","v",m73.USER,"05d829a5ef63e5311cd86616c2a2edd45af48f590ae6a80bfd101c63372e0354"),
 ("media_is_referenced","text,text",("p_bucket","p_path"),("text","text"),"boolean","sql","s",shape.OWN,"06bbdc310bd0c51bb9d19d0ff287ee27f74f1cf13c5e6bbb87c4d8157d009c8b"),
)
# Relation, exact trigger/function name, tgtype event bits, source UPDATE OF column.
TRIGGERS=(("blocked_users","invalidate_stale_push",5,None),("matches","invalidate_stale_push",17,"status"),("user_suspensions","invalidate_stale_push",21,None),("messages","invalidate_stale_push",17,"deleted_at"),("profiles","queue_replaced_media",17,"avatar_url"),("item_images","queue_replaced_media",25,None),("item_videos","queue_replaced_media",25,None))
def stage_ok(stage):ck(type(stage)is int and stage in STAGES)
def admit(src):
    ck(type(src)is bytes and len(src)==ORIGINAL[1]and hashlib.sha256(src).hexdigest()==ORIGINAL[2]and hashlib.sha1(b"blob "+str(len(src)).encode()+b"\0"+src).hexdigest()==ORIGINAL[3]and src[:7]==b"BEGIN;\n"and src[-8:]==b"COMMIT;\n")
    v=src[7:-8];ck(len(v)==DERIVATIVE[0]and hashlib.sha256(v).hexdigest()==DERIVATIVE[1]and v.endswith(b"\n"));return v
def sig(v):return v[0]+"("+v[1]+")"
def function_shape(v):
    n,args,names,inputs,ret,lang,vol,acl,b=v
    s=c66.function_shape(sig(v),names,inputs,ret,False,lang,vol,0)
    if not inputs:
        s=m72.once(s,"p.proargnames=ARRAY[]::text[]","p.proargnames IS NULL")
        s=m72.once(s,"ARRAY(SELECT x FROM unnest(p.proargtypes::oid[])x)=ARRAY[]::oid[]","p.proargtypes=''::oidvector")
    return s
def function_gates(stage):
    stage_ok(stage);out=[]
    for v in FUNS:
        n,_,_,_,_,_,_,roles,_=v;ref=shape.lit("public."+sig(v))+"::regprocedure::oid"
        out.append("(SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace WHERE n.nspname='public' AND p.proname="+shape.lit(n)+")="+str(int(stage==188)))
        if stage==187:out.append("to_regprocedure("+shape.lit("public."+sig(v))+") IS NULL");continue
        out.extend((function_shape(v),shape.exact_function_acl(sig(v),roles)))
        for role in ("PUBLIC","anon","authenticated","service_role"):
            actor=shape.lit(role.lower())+"::name";want=str(role in roles).lower()
            out.extend(("has_function_privilege("+actor+","+ref+",'EXECUTE') IS "+want,"has_function_privilege("+actor+","+ref+",'EXECUTE WITH GRANT OPTION') IS false"))
        for role in ("anon","authenticated"):
            extra=" OR has_function_privilege(r.oid,"+ref+",'EXECUTE') IS DISTINCT FROM false"if role not in roles else ""
            out.append("NOT EXISTS(SELECT 1 FROM pg_roles c CROSS JOIN pg_roles r WHERE c.rolname="+shape.lit(role)+" AND pg_has_role(c.oid,r.oid,'SET') IS DISTINCT FROM false AND (has_function_privilege(r.oid,"+ref+",'EXECUTE WITH GRANT OPTION') IS DISTINCT FROM false"+extra+"))")
    return tuple(out)
TARGET_CAP=32768
TARGET_SQL=("WITH want(i,sig) AS (VALUES "+",".join("("+str(i)+","+shape.lit("public."+sig(v))+")"for i,v in enumerate(FUNS))+"), f AS (SELECT w.i,p.* FROM want w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) "
 "SELECT coalesce(json_agg(json_build_array(f.i,f.oid::bigint,f.proowner::bigint,f.prosecdef,encode(sha256(convert_to(f.prosrc,'UTF8')),'hex'),encode(sha256(convert_to((to_jsonb(f)-'i')::text,'UTF8')),'hex'),f.proargdefaults::text,f.proacl::text,(SELECT json_agg(json_build_array(a.name,a.grantor,a.privilege_type,a.is_grantable) ORDER BY a.name COLLATE \"C\",a.grantor COLLATE \"C\",a.privilege_type COLLATE \"C\",a.is_grantable) FROM (SELECT CASE WHEN x.grantee=0 THEN 'PUBLIC' ELSE pg_get_userbyid(x.grantee)::text END name,pg_get_userbyid(x.grantor)::text grantor,x.privilege_type,x.is_grantable FROM aclexplode(f.proacl)x) a)) ORDER BY f.i),'[]'::json)::text FROM f;\n").encode()
def parse_targets(frame,stage,owner):
    stage_ok(stage);ck(prior.oid(owner));rows=p.frame(frame,TARGET_CAP)
    ck(type(rows)is list and len(rows)==(4 if stage==188 else 0));out={}
    for i,(x,v) in enumerate(zip(rows,FUNS)):
        ck(type(x)is list and len(x)==9 and type(x[0])is int and x[0]==i and prior.oid(x[1])and x[2]==owner and x[3]is True and x[4]==v[-1]and prior.digest(x[5])and x[6]is None and type(x[7])is str and bool(x[7])and len(x[7])<=8192)
        want=[[n,"postgres","EXECUTE",False]for n in sorted(v[-2])]
        ck(type(x[8])is list and x[8]==want and all(q[3]is False for q in x[8]));out[v[0]]=tuple(x[1:8])+(tuple(tuple(q)for q in x[8]),)
    ck(len({v[0]for v in out.values()})==len(out));return out
def jobs_gate(stage):
    stage_ok(stage);g=m72.jobs_gate(175);ck(g.count(OLD_KIND)==1)
    return tuple(NEW_KIND if v==OLD_KIND and stage==188 else v for v in g)
def kind_ast(n,stage):
    stage_ok(stage);d=raw.start_fields(n,"SCALARARRAYOPEXPR","opno opfuncid hashfuncid negfuncid useOr inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":"98","opfuncid":"67","hashfuncid":"0","negfuncid":"0","useOr":"true","inputcollid":"100","location":"@source-offset"})
    a,b=evo.listof(d["args"]);evo.var(a,1,evo.Col(2,"kind",25,"text",-1,100))
    d=raw.start_fields(b,"ARRAYEXPR","array_typeid array_collid element_typeid elements multidims location")
    ck({k:v for k,v in d.items()if k!="elements"}=={"array_typeid":"1009","array_collid":"100","element_typeid":"25","multidims":"false","location":"@source-offset"})
    els=evo.listof(d["elements"]);want=KINDS if stage==188 else m72.KINDS;ck(len(els)==len(want))
    for e,v in zip(els,want):
        if v!="media_cleanup":m72.text_const(e,v);continue
        ck(isinstance(e,p.Node)and e.tag=="CONST"and p.fieldset(e)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
        expect={"consttype":"25","consttypmod":"-1","constcollid":"100","constlen":"-1","constbyval":"false","constisnull":"false","location":"@source-offset"};ck(all(p.field(e,k)==x for k,x in expect.items()))
        vals=tuple(vv for k,vv in e.fields if k==":constvalue");data=v.encode("utf8");size=len(data)+4;enc=(size<<2).to_bytes(4,"little")+data
        ck(len(vals)==1 and len(vals[0])==2 and vals[0][0]==str(size)and isinstance(vals[0][1],p.Group)and vals[0][1].bracket=="["and vals[0][1].values==tuple(str(x if x<128 else x-256)for x in enc))
    return True
def parse_jobs(b,stage):
    stage_ok(stage);x=p.frame(b,m72.JOBS_CAP)
    ck(type(x)is list and len(x)==20 and all(prior.oid(v)for v in x[:4])and x[2]==x[3]and x[4]=="c"and x[5]is True and x[6]is False and x[7]is False and x[8]is True and type(x[9])is int and x[9]==0 and x[10]is False)
    ck(type(x[11])is list and len(x[11])==1 and type(x[11][0])is int and x[11][0]==2 and type(x[12])is int and x[12]==2 and type(x[13])is int and x[13]==25 and type(x[14])is int and x[14]==-1 and type(x[15])is int and x[15]==100 and x[16]is False)
    ck(type(x[17])is str and bool(x[17])and prior.digest(x[18])and type(x[19])is int and x[19]==0)
    ck(kind_ast(p.parse_node(x[17]),stage)is True)
    return (x[0],x[1],x[2],x[17],x[18])
REL_CAP=32768
REL_SQL=("WITH want(n,attribute) AS (VALUES "+",".join("("+shape.lit(rel)+","+("NULL::text"if col is None else shape.lit(col)) +")"for rel,_,_,col in sorted(TRIGGERS))+"), rows AS (SELECT w.n,c.oid,c.relowner,c.relkind,c.relrowsecurity,c.relforcerowsecurity,a.attnum,a.attname,a.atttypid,a.atttypmod,a.attcollation,a.attisdropped FROM want w JOIN pg_namespace n ON n.nspname='public' JOIN pg_class c ON c.relnamespace=n.oid AND c.relname=w.n LEFT JOIN pg_attribute a ON a.attrelid=c.oid AND a.attnum>0 AND a.attname=w.attribute) "
 "SELECT json_agg(json_build_array(n,oid::bigint,relowner::bigint,relkind::text,relrowsecurity,relforcerowsecurity,attnum,attname::text,atttypid::bigint,atttypmod,attcollation::bigint,attisdropped) ORDER BY n COLLATE \"C\")::text FROM rows;\n").encode()
def parse_rels(b,frame):
    ck(isinstance(frame,prev.Frame)and frame.stage==187)
    rows=p.frame(b,REL_CAP);ck(type(rows)is list and len(rows)==7);out={}
    directory=frame.directory.rels;owner=frame.routines.owner
    for x,(n,fn,typ,col)in zip(rows,sorted(TRIGGERS)):
        ck(type(x)is list and len(x)==12 and x[0]==n and prior.oid(x[1])and x[2]==owner and x[3]=="r"and x[4]is True and x[5]is False and directory.get(x[1])==("public",n,"r",owner))
        if col is None:ck(x[6:]==[None]*6)
        else:
            # Exact attnums from immutable #1/#3/#111 and intervening source chronology.
            want={"matches":(6,"status",25,-1,100),"messages":(9,"deleted_at",1184,-1,0),"profiles":(4,"avatar_url",25,-1,100)}
            ck(n in want and tuple(x[6:11])==want[n] and all(type(x[j])is int for j in(6,8,9,10))and x[11]is False)
            if n in ("matches","messages"):
                t=frame.routines.tables[n];ck(t[0]==x[1]and t[1]==owner)
                candidates=[v for v in t[5]if v[1]==col];ck(len(candidates)==1 and tuple(x[6:11])==candidates[0][:5]and candidates[0][5]is False)
                if n=="messages":ck(x[8:11]==[1184,-1,0])
            else:
                ck(n=="profiles"and x[1]==frame.metadata.context.profiles.oid)
                cc=[v for v in frame.metadata.context.profiles.cols if v.name==col];ck(len(cc)==1 and tuple(x[6:11])==(cc[0].attnum,cc[0].name,cc[0].typ,cc[0].typmod,cc[0].coll))
                ck(x[8:11]==[25,-1,100])
        out[n]=tuple(x[1:])
    ck(len({v[0]for v in out.values()})==7);return out
TRIGGER_CAP=32768
TRIGGER_SQL=b"""SELECT COALESCE(json_agg(json_build_array(c.relname::text,t.tgname::text,t.oid::bigint,t.tgrelid::bigint,t.tgfoid::bigint,t.tgtype,t.tgenabled::text,t.tgisinternal,t.tgattr::smallint[],t.tgqual IS NULL,t.tgparentid::bigint,t.tgconstrrelid::bigint,t.tgconstrindid::bigint,t.tgconstraint::bigint,t.tgdeferrable,t.tginitdeferred,t.tgnargs,t.tgargs=decode('','hex'),t.tgoldtable IS NULL,t.tgnewtable IS NULL,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex')) ORDER BY c.relname::text COLLATE "C",t.tgname::text COLLATE "C"),'[]'::json)::text FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND t.tgname IN ('invalidate_stale_push','queue_replaced_media');
"""
def parse_triggers(b,stage,rels,targets):
    stage_ok(stage);rows=p.frame(b,TRIGGER_CAP);ck(type(rows)is list and len(rows)==(7 if stage==188 else 0));out={}
    for x,(n,fn,bits,col)in zip(rows,sorted(TRIGGERS)):
        ck(type(x)is list and len(x)==21 and x[:2]==[n,fn]and prior.oid(x[2])and x[3]==rels[n][0]and x[4]==targets[fn][0]and type(x[5])is int and x[5]==bits and x[6]=="O"and x[7]is False)
        want=[]if col is None else[rels[n][5]]
        ck(type(x[8])is list and x[8]==want and all(type(v)is int for v in x[8])and x[9]is True and all(type(v)is int and v==0 for v in x[10:14])and x[14]is False and x[15]is False and type(x[16])is int and x[16]==0 and all(v is True for v in x[17:20])and prior.digest(x[20]))
        out[n]=tuple(x)
    ck(len({v[2]for v in out.values()})==len(out));return out
SAFETY=("current_user='postgres' AND session_user='postgres' AND current_database()='postgres' AND inet_client_addr() IS NULL AND current_schemas(false)=ARRAY['pg_catalog']::name[] AND current_setting('session_replication_role')='origin' AND current_setting('server_version_num')='170012'",j59.WORKER)+tuple("NOT EXISTS(SELECT 1 FROM public."+n+")"for n in sorted({x[0]for x in TRIGGERS}|{"background_jobs","notifications","video_viewers"}))+("NOT EXISTS(SELECT 1 FROM auth.users) AND NOT EXISTS(SELECT 1 FROM storage.objects)",)
@dataclass(frozen=True)
class Receipt:
    stage:int
    jobs:tuple
    targets:dict
    rels:dict
    triggers:dict
def labels(stage):stage_ok(stage);return ("j76_sterile","j76_jobs_gate","j76_jobs_raw","j76_function_gates","j76_targets","j76_trigger_relations","j76_trigger_rows")
def capture(s,stage,frame,emit):
    stage_ok(stage);ck(isinstance(frame,prev.Frame)and frame.stage==187)
    s.write(old.SCOPE);emit("j76_sterile");old.scalar(s,prior.bool_sql(SAFETY))
    emit("j76_jobs_gate");old.scalar(s,prior.bool_sql(jobs_gate(stage)))
    emit("j76_jobs_raw");s.write(m72.JOBS_SQL);jobs=parse_jobs(s.line(m72.JOBS_CAP),stage)
    emit("j76_function_gates");old.scalar(s,prior.bool_sql(function_gates(stage)))
    emit("j76_targets");s.write(TARGET_SQL);targets=parse_targets(s.line(TARGET_CAP),stage,frame.routines.owner)
    emit("j76_trigger_relations");s.write(REL_SQL);rels=parse_rels(s.line(REL_CAP),frame)
    emit("j76_trigger_rows");s.write(TRIGGER_SQL);triggers=parse_triggers(s.line(TRIGGER_CAP),stage,rels,targets)
    s.write(old.RESTORE);return Receipt(stage,jobs,targets,rels,triggers)
def catalog_sets():
    add={prior.fn(v[0],v[1],acl)for v in FUNS for acl in(False,True)}|{("trigger","public",n,fn)for n,fn,_,_ in TRIGGERS}
    change={prior.pub("constraint","background_jobs",m72.JOBS)}
    ck(len(add)==15 and len(change)==1);return add,set(),change
def delta(before,after,oldFrame):
    ck(isinstance(before,Receipt)and isinstance(after,Receipt)and (before.stage,after.stage)==STAGES and before.rels==after.rels and before.targets=={}and before.triggers=={} and isinstance(oldFrame,prev.Frame)and oldFrame.stage==187)
    ck(before.jobs[0]!=after.jobs[0]and before.jobs[1:3]==after.jobs[1:3]and before.jobs[3]!=after.jobs[3]and before.jobs[4]==after.jobs[4])
    ck(kind_ast(p.parse_node(before.jobs[3]),187)is True and kind_ast(p.parse_node(after.jobs[3]),188)is True)
    ck(set(after.targets)=={v[0]for v in FUNS}and set(after.triggers)=={v[0]for v in TRIGGERS})
    ck(not {v[0]for v in after.targets.values()}&set(oldFrame.directory.funcs)and not {v[2]for v in after.triggers.values()}&set(oldFrame.directory.triggers))
    ck(len({v[0]for v in after.targets.values()})==4 and len({v[2]for v in after.triggers.values()})==7)
    return True
def run(*args,**kwargs):
    raise old.HOLD("J76 source-only held: exact actual187, predecessor rebind and independently reviewed full scope")
