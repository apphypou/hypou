"""J68 held exact original167 wrapper-only derivative and strict metadata gates."""
import hashlib,json,re,stat
from j61_shape import lit
import j61_shape as shape
import j63_meta as prior
import j65_meta as m65
import j65_receipts as rec65
import j66_capture as c66
import j66_receipts as r66
import j68_predicates as predicate
import j68_raw as raw_policy
from j62_policy import frame
ck=prior.ck
ORDINALS=(167,)
PIN=("supabase/migrations/20261005120000_private_item_media.sql",6585,"61b99551109c4ccb932466dd8b90991c5a20d88791f1f2261af884af714a7dd8","cea33a4ee7df1ab9633aaa71de34c0a5245c3cdc")
DERIVED=(6570,"628764ccc124f39fd7ec48677a3afdcb141504e348596a53ad323cc9ab4110b3")
WRAPPERS=((2,b"BEGIN;\n","b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce"),(102,b"COMMIT;\n","e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3"))
def derive(original):
    ck(type(original)is bytes and len(original)==PIN[1]and original.endswith(b"\n")and hashlib.sha256(original).hexdigest()==PIN[2]and hashlib.sha1(b"blob "+str(PIN[1]).encode()+b"\0"+original).hexdigest()==PIN[3])
    lines=original.splitlines(keepends=True)
    ck(len(lines)==102 and tuple((i,l)for i,l in enumerate(lines,1)if l in (b"BEGIN;\n",b"COMMIT;\n"))==tuple((i,v)for i,v,h in WRAPPERS))
    for i,v,h in WRAPPERS:ck(lines[i-1]==v and hashlib.sha256(v).hexdigest()==h)
    derived=b"".join(l for i,l in enumerate(lines,1)if i not in {v[0]for v in WRAPPERS})
    ck(len(derived)==DERIVED[0]and hashlib.sha256(derived).hexdigest()==DERIVED[1]and derived!=original)
    return derived
def read_source(root):
    f=root/PIN[0];ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode)and f.stat().st_nlink==1 and f.stat().st_size==PIN[1])
    orig=f.read_bytes();derive(orig);return orig
DELETE=(("storage","objects","Item images are publicly accessible"),("storage","objects","Anyone can view item videos storage"))
ADD=(("storage","objects","Authorized item media readers"),("storage","objects","Item uploads must belong to an existing owned item"))
MEDIA_OLD="4f73fdc5082cba441be66e2ea72861515d10aef8c4c777f10324cc4b5e78ed15"
MEDIA_NEW="467bbc312e50a58d516a4606285c4794e3b366e03885fbb799008d9615fbd4ce"
FUNS=(
 ("is_public_item_media","text,text",("p_bucket","p_path"),("text","text"),"boolean","sql","s","2dbd159687e14b07f558a4b658803fcd4e1456af47337c213788ecd25a3bbed9",False),
 ("normalize_item_media_url","text,text,uuid,uuid",("p_url","p_bucket","p_owner","p_item"),("text","text","uuid","uuid"),"text","plpgsql","v","5f6bb2c12dea2d2dd4840069592bcea9ac506aa8c9a9b968ba95bc916b719d75",True),
)
CAT_DROP={("policy",)+k for k in DELETE}
CAT_ADD={("policy",)+k for k in ADD}|{prior.fn(n,a,acl)for n,a,*_ in FUNS for acl in (False,True)}
CAT_CHANGE={prior.fn("validate_item_media_url","")}
def catalog_delta(b,a):
    ck(type(b)is dict and type(a)is dict and (set(a)-set(b),set(b)-set(a),{k for k in set(a)&set(b)if a[k]!=b[k]})==(CAT_ADD,CAT_DROP,CAT_CHANGE));return True
def function_gates(stage):
    ck(type(stage)is int and stage in (166,167));out=[]
    for n,a,names,inputs,ret,lang,vol,body,storage in FUNS:
        sig=n+"("+a+")"
        out.append("(SELECT count(*) FROM pg_proc p JOIN pg_namespace ns ON ns.oid=p.pronamespace WHERE ns.nspname='public' AND p.proname="+lit(n)+")="+str(int(stage==167)))
        if stage==166:out.append("to_regprocedure("+lit("public."+sig)+") IS NULL");continue
        shape_sql=c66.function_shape(sig,names,inputs,ret,False,lang,vol,0)
        if storage:
            old="p.proconfig=ARRAY['search_path=public']::text[]";ck(shape_sql.count(old)==1)
            shape_sql=shape_sql.replace(old,"p.proconfig=ARRAY['search_path=public, storage']::text[]")
        effective=prior.effective("notify_push(uuid,text,text,jsonb)",True)
        old_eff=lit("public.notify_push(uuid,text,text,jsonb)");ck(effective.count(old_eff)==4)
        out.extend((shape_sql,shape.exact_function_acl(sig,shape.OWN),effective.replace(old_eff,lit("public."+sig))))
    return tuple(out)
# Zero app/media/storage rows, no statement-level UPDATE hooks/rules, origin
# replication mode, actual table owner/bypass RLS. Exact row-level guards
# restored after the wrapper-only derivative; no app routine calls are allowed.
APP_TABLES=("public.item_images","public.item_videos")
SAFETY=(
 "current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.item_images) AND NOT EXISTS(SELECT 1 FROM public.item_videos) AND NOT EXISTS(SELECT 1 FROM storage.objects) AND NOT EXISTS(SELECT 1 FROM public.runtime_settings)",
 "((SELECT count(*)=2 AND bool_and(relowner='postgres'::regrole AND relkind='r' AND relrowsecurity) FROM pg_class WHERE oid IN ('public.item_images'::regclass,'public.item_videos'::regclass))) IS TRUE",
 "NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgrelid IN ('public.item_images'::regclass,'public.item_videos'::regclass,'storage.buckets'::regclass) AND tgenabled IN ('A','O') AND (tgtype::int&16)=16 AND (tgtype::int&1)=0)",
 "NOT EXISTS(SELECT 1 FROM pg_rewrite WHERE ev_class IN ('public.item_images'::regclass,'public.item_videos'::regclass,'storage.buckets'::regclass))",
 shape.trigger("item_images","item_images_require_moderation","item_media_requires_moderation",29),
 shape.trigger("item_videos","item_videos_require_moderation","item_media_requires_moderation",29,("item_id","video_url","thumbnail_url")),
 shape.trigger("item_images","validate_item_image_url","validate_item_media_url",23,("item_id","image_url")),
 shape.trigger("item_videos","validate_item_video_url","validate_item_media_url",23,("item_id","video_url","thumbnail_url")),
)
TRIGGER_SQL=b"""WITH rows AS (
 SELECT t.oid::bigint o,t.tgrelid::bigint rel,t.tgname::text n,t.tgenabled::text e,t.tgfoid::bigint f,encode(sha256(convert_to(to_jsonb(t)::text,'UTF8')),'hex') digest
 FROM pg_trigger t WHERE t.tgrelid IN ('public.item_images'::regclass,'public.item_videos'::regclass) ORDER BY t.oid
) SELECT json_agg(json_build_array(o,rel,n,e,f,digest) ORDER BY o)::text FROM rows;
"""
TRIGGER_CAP=16384
def parse_triggers(b):
    x=frame(b,TRIGGER_CAP);ck(type(x)is list and 4<=len(x)<=64);out={};last=0
    for row in x:
        ck(type(row)is list and len(row)==6 and prior.oid(row[0])and row[0]>last and prior.oid(row[1])and type(row[2])is str and row[2] and row[3]in("O","D","R","A")and prior.oid(row[4])and prior.digest(row[5]))
        out[row[0]]=tuple(row[1:]);last=row[0]
    return out
NEW_TARGET_CAP=4096
NEW_TARGET_SQL=("WITH wanted(i,sig) AS (VALUES "+",".join("("+str(i)+","+lit("public."+n+"("+a+")")+")"for i,(n,a,*_)in enumerate(FUNS))+"), rows AS (SELECT w.i,p.oid::bigint,encode(sha256(convert_to(p.prosrc,'UTF8')),'hex') body,encode(sha256(convert_to(to_jsonb(p)::text,'UTF8')),'hex') digest FROM wanted w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT coalesce(json_agg(json_build_array(i,oid,body,digest) ORDER BY i),'[]'::json)::text FROM rows;\n").encode()
def new_targets(b,stage):
    x=frame(b,NEW_TARGET_CAP);ck(type(x)is list and len(x)==(2 if stage==167 else 0));out={}
    for i,(row,fun) in enumerate(zip(x,FUNS)):
        ck(type(row)is list and len(row)==4 and type(row[0])is int and row[0]==i and prior.oid(row[1])and row[2]==fun[-2] and prior.digest(row[3]))
        out[fun[0]]=tuple(row[1:])
    ck(len({v[0]for v in out.values()})==len(out));return out
POLICY_CAP=65536
POLICY_SQL=("SELECT coalesce(json_agg(json_build_array(p.polname::text,p.oid::bigint,pg_get_expr(p.polqual,p.polrelid,true),pg_get_expr(p.polwithcheck,p.polrelid,true)) ORDER BY p.polname COLLATE \"C\"),'[]'::json)::text FROM pg_policy p WHERE p.polrelid='storage.objects'::regclass AND p.polname IN ("+",".join(lit(k[2])for k in ADD)+");\n").encode()
def check_policies(b,stage,pol,ctx,rel,role):
    rows=frame(b,POLICY_CAP);ck(type(rows)is list and len(rows)==(2 if stage==167 else 0))
    ck({k for k in DELETE if k in pol}==(set(DELETE)if stage==166 else set())and {k for k in ADD if k in pol}==(set(ADD)if stage==167 else set()))
    if stage==166:return ()
    out=[]
    for i,(entry,key) in enumerate(zip(rows,ADD)):
        ck(type(entry)is list and len(entry)==4 and entry[0]==key[2]and prior.oid(entry[1]))
        v=pol[key];ck(type(v)is tuple and len(v)==9 and v[0]==entry[1] and v[1]==rel and v[2]==("r"if i==0 else"a")and v[3]is(i==0)and v[4]==[role])
        if i==0:
            ck(entry[3] is None and v[6]is None and v[8]is None and type(entry[2])is str and type(v[5])is str)
            ck(predicate.exact(entry[2],"read")is True and raw_policy.exact(v[7],"read",ctx)is True)
        else:
            ck(entry[2]is None and v[5]is None and v[7]is None and type(entry[3])is str and type(v[6])is str)
            ck(predicate.exact(entry[3],"write")is True and raw_policy.exact(v[8],"write",ctx)is True)
        out.append(entry[1])
    ck(len(set(out))==2);return tuple(out)
ITEM_BUCKETS=("item-images","item-videos")
def bucket_gate(rows,stage):
    ck(type(rows)is tuple and len(rows)==5)
    d={r66.obj(x)["id"]:r66.obj(x)for x in rows};ck(len(d)==5)
    ck(all(n in d and d[n]["name"]==n and d[n]["public"]is(stage==166)for n in ITEM_BUCKETS))
    ck(d["chat-media"]["public"]is False and d["chat-media-private"]["public"]is False)
    return True
def project_buckets(rows,stage,legacy=False):
    ck(bucket_gate(rows,stage)is True);out=[]
    for row in rows:
        n=r66.obj(row)["id"]
        if (stage==167 and n in ITEM_BUCKETS)or(legacy and n=="chat-media"):
            ck(row.count(b'"public": false')==1)
            row=row.replace(b'"public": false',b'"public": true')
        out.append(row)
    return tuple(out)
def bucket_delta(b,a):
    ck(bucket_gate(b,166)is True and bucket_gate(a,167)is True and project_buckets(a,167)==b)
    return True
BUCKET_PRIOR_SQL=b"""SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(CASE WHEN b.id IN ('item-images','item-videos') THEN jsonb_set(to_jsonb(b),'{public}','true'::jsonb,false) ELSE to_jsonb(b) END ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets);
"""
BUCKET_LEGACY_SQL=b"""SELECT 'BUCKET:'||encode(sha256(convert_to((SELECT jsonb_agg(CASE WHEN b.id IN ('chat-media','item-images','item-videos') THEN jsonb_set(to_jsonb(b),'{public}','true'::jsonb,false) ELSE to_jsonb(b) END ORDER BY b.id) FROM storage.buckets b)::text,'UTF8')),'hex') WHERE (SELECT count(*)=5 FROM storage.buckets);
"""
def policy_delta(b,a):
    ck(set(b)-set(a)==set(DELETE)and set(a)-set(b)==set(ADD)and all(b[k]==a[k]for k in set(a)&set(b)))
    ck(all(a[k][0]not in {v[0]for v in b.values()}for k in ADD))
    return True
def raw_delta(b,a):
    drops={k[2]for k in DELETE};adds={k[2]for k in ADD}
    ck(set(b)-set(a)==drops and set(a)-set(b)==adds and all(b[k]==a[k]for k in set(b)&set(a)));return True
def stock_projection(stage,raw,prior_pair,new_pair):
    keys=m65.NEW_STORAGE+(ADD if stage==167 else ())
    ids=prior_pair+new_pair;ck(len(ids)==len(keys)and all(prior.oid(v)for v in ids)and len(set(ids))==len(ids))
    accepted={k[2]:i for k,i in zip(keys,ids)}
    ck(not set(accepted)&set(rec65.LEGACY_EXCLUDES)and all(n in raw and raw[n][0]==v for n,v in accepted.items()))
    members=[z for _,z in sorted(v for n,v in raw.items()if n not in set(rec65.LEGACY_EXCLUDES)|set(accepted))]
    md5=hashlib.md5(b"["+b", ".join(members)+b"]").hexdigest()
    names=",".join(lit(n)for n in sorted(rec65.LEGACY_EXCLUDES))
    clauses=" OR ".join("(p.polname="+lit(n)+" AND p.oid="+str(v)+"::oid)"for n,v in accepted.items())
    sql=("SELECT md5(coalesce(jsonb_agg(to_jsonb(p) order by p.oid)::text,'[]')) from pg_policy p where p.polrelid='storage.objects'::regclass and p.polname not in ("+names+") AND NOT ("+clauses+");\n").encode()
    return md5,sql
