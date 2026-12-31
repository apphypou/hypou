"""J66 data-free raw buckets, exact physical metadata and target receipts."""
import hashlib,json,re
import j66_meta as m
import j65_receipts as prior_rec
import j65_capture as prior_extra
import j63_meta as prior
ck=m.ck
BUCKET_KEYS={"id","name","owner","created_at","updated_at","public","avif_autodetection","file_size_limit","allowed_mime_types","owner_id","type","versioning_status","lifecycle_configuration","lifecycle_configuration_generation"}
BUCKET_CAP=16384
BUCKET_SQL=b"""WITH rows AS (
 SELECT json_agg(to_jsonb(b)::text ORDER BY b.id)::text AS body FROM storage.buckets b
) SELECT CASE WHEN octet_length(body)<16383 THEN body ELSE 'HOLD' END FROM rows;
"""
def frame(raw,cap):
    ck(type(raw)is bytes and 1<len(raw)<cap and raw.endswith(b"\n")and raw.count(b"\n")==1)
    return json.loads(raw)
def obj(raw):
    def pairs(v):
        d=dict(v);ck(len(d)==len(v));return d
    d=json.loads(raw,object_pairs_hook=pairs);ck(type(d)is dict);return d
def bucket_hash(raw):
    return hashlib.sha256(b"["+b", ".join(raw)+b"]").hexdigest()
def parse_buckets(raw,stage,outer_digest):
    x=frame(raw,BUCKET_CAP);ck(type(x)is list and len(x)==5 and all(type(v)is str for v in x))
    rows=tuple(v.encode("UTF8")for v in x);d={}
    for b in rows:
        v=obj(b);ck(set(v)==BUCKET_KEYS and type(v["id"])is str and v["id"] and type(v["name"])is str and v["id"]not in d and type(v["public"])is bool)
        d[v["id"]]=v
    ck("chat-media"in d and "chat-media-private"in d and d["chat-media"]["name"]=="chat-media"and d["chat-media"]["public"]is(stage==160)and d["chat-media-private"]["public"]is False)
    ck(bucket_hash(rows)==outer_digest)
    return rows
def bucket_delta(i,b,a):
    if i!=161:ck(a==b);return True
    ck(type(b)is tuple and type(a)is tuple and len(a)==len(b)==5)
    changed=0
    for x,y in zip(b,a):
        v=obj(x);w=obj(y);ck(v["id"]==w["id"])
        if v["id"]=="chat-media":
            ck(v["public"]is True and w["public"]is False and {**v,"public":False}==w)
            ck(x.count(b'"public": true')==1 and y==x.replace(b'"public": true',b'"public": false'))
            changed+=1
        else:ck(x==y)
    ck(changed==1);return True
# Capture only exact physical projected table/column metadata; hash actual
# pg_attribute row and defaults, preserve all old records equal.
COL_CAP=65536
COL_SQL=b"""WITH want AS (
 SELECT c.oid,c.relname FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relname IN ('items','profiles','trade_item_reservations')
), rows AS (
 SELECT w.oid::bigint oid,w.relname::text name,a.attnum,a.attname::text col,a.atttypid::bigint typ,a.atttypmod,a.attcollation::bigint coll,a.attnotnull,a.attisdropped,
 encode(sha256(convert_to(jsonb_build_array(to_jsonb(a),to_jsonb(d))::text,'UTF8')),'hex') digest
 FROM want w JOIN pg_attribute a ON a.attrelid=w.oid AND a.attnum>0 LEFT JOIN pg_attrdef d ON d.adrelid=w.oid AND d.adnum=a.attnum
) SELECT json_agg(json_build_array(oid,name,attnum,col,typ,atttypmod,coll,attnotnull,attisdropped,digest) ORDER BY name COLLATE "C",attnum)::text FROM rows;
"""
def parse_columns(raw,stage,ctx):
    rows=frame(raw,COL_CAP);ck(type(rows)is list and 1<=len(rows)<=256)
    rels={"items":ctx[3],"profiles":ctx[4]}
    if stage>=164:rels["trade_item_reservations"]=ctx[6]
    d={};last=None
    for r in rows:
        ck(type(r)is list and len(r)==10 and type(r[1])is str and r[1]in rels and prior.oid(r[0])and r[0]==rels[r[1]])
        ck(type(r[2])is int and 1<=r[2]<=32767 and type(r[3])is str and r[3]and type(r[4])is int and 0<=r[4]<=4294967295 and type(r[5])is int and type(r[6])is int and 0<=r[6]<=4294967295 and type(r[7])is bool and type(r[8])is bool and prior.digest(r[9]))
        k=(r[1],r[2]);ck(k not in d and(last is None or last<k));d[k]=tuple(r);last=k
    ck(set(k[0]for k in d)==set(rels))
    def get(tab,name):
        rows=[r for k,r in d.items()if k[0]==tab and r[3]==name and not r[8]];ck(len(rows)==1);return rows[0]
    for name in ("latitude","longitude"):
        r=get("profiles",name);ck(r[4:7]==(701,-1,0))
    if stage>=164:
        for name in ("latitude","longitude"):
            r=get("items",name);ck(r[4:9]==(701,-1,0,False,False))
        ck(tuple(r[3]for k,r in d.items()if k[0]=="trade_item_reservations")==("item_id","match_id"))
        for name in ("item_id","match_id"):ck(get("trade_item_reservations",name)[4:9]==(2950,-1,0,True,False))
    else:ck(not any(k[0]=="items"and r[3]in ("latitude","longitude")and not r[8]for k,r in d.items()))
    return d
def column_delta(i,b,a):
    if i!=164:ck(b==a);return True
    ck(set(b)<=set(a)and all(a[k]==b[k]for k in b))
    last=max(k[1]for k in b if k[0]=="items")
    expected={("items",last+1),("items",last+2),("trade_item_reservations",1),("trade_item_reservations",2)}
    ck(set(a)-set(b)==expected and a["items",last+1][3]=="latitude"and a["items",last+2][3]=="longitude")
    return True
def coord_columns(cols):
    return tuple(next(r[2]for k,r in cols.items()if k[0]=="items"and r[3]==n and not r[8])for n in ("latitude","longitude"))
COORD_SQL=b"SELECT json_build_array(oid::bigint,conbin::text,pg_get_expr(conbin,conrelid,true))::text FROM pg_constraint WHERE conrelid='public.items'::regclass AND conname='items_valid_coordinates' AND contype='c' AND convalidated AND NOT condeferrable AND NOT condeferred;\n"
EVENT_ID_SQL=b"SELECT oid::bigint FROM pg_constraint WHERE conrelid='public.product_events'::regclass AND conname='product_events_event_name_check' AND contype='c';\n"
def parse_event(raw):
    ck(type(raw)is bytes and re.fullmatch(rb"[1-9][0-9]{0,9}\n",raw)is not None);n=int(raw);ck(prior.oid(n));return n
TARGETS=(
 ("is_staff","uuid","58a48d4e6d352c5ecf64c2617b080f9052cd7f9afa8832a08d36af6c1dfaf9f7",None,None,160),
 ("has_role","uuid,public.app_role","f4f0710443a3b3d33b629efb37ac943b729625459fd727e2ffccb754f5da9a9b",None,None,160),
 ("is_match_participant","uuid","714decc7459237c13807d148f1c5c068d5b1b1205a7d98088cb11aa5dbca955a",None,None,160),
 ("create_proposal","uuid[],uuid,integer","5286a9e1e48a19fb8eaac826d35afebf45dc1c9d648e8336a9caf9001299b5a6","f708e812abbb2b00bfd78f44e5199f45131bbf9a88d46e857271d49485b84c32","0",160),
 ("get_profile_wishlist","uuid","ab659ee046e9c1922bf60a0b61cfbf55c59bcd398d03a4c3a7ee12dd0dad95b2",None,None,163),
 ("reserve_trade_items","","2e2cd20099207ceec59767a66ac6305d50f0c6aa23e69aa335d1a4dd7bfa8b4f",None,None,164),
 ("adaptive_feed","uuid,jsonb,integer,uuid[]","3b20f63922ecf742417344e57dae94b3bd0533a50e57f65531b079ccfb2f9f2d",None,"'{}'::jsonb, 30, ARRAY[]::uuid[]",164))
TGT_CAP=8192
def targets_sql(stage):
    wanted=[v for v in TARGETS if stage>=v[-1]]
    vals=",".join("("+str(i)+","+prior.literal("public."+n+"("+a+")")+")"for i,(n,a,*_)in enumerate(wanted))
    return ("WITH wanted(i,sig) AS (VALUES "+vals+"), rows AS (SELECT w.i,p.oid::bigint,p.prosecdef,encode(sha256(convert_to(p.prosrc,'UTF8')),'hex') body,encode(sha256(convert_to((to_jsonb(p)-'oid'-'prosrc'-'proargdefaults')::text,'UTF8')),'hex') other,pg_get_expr(p.proargdefaults,0,true) defaults FROM wanted w JOIN pg_proc p ON p.oid=to_regprocedure(w.sig)) SELECT json_agg(json_build_array(i,oid,prosecdef,body,other,defaults) ORDER BY i)::text FROM rows;\n").encode()
def parse_targets(raw,stage,ctx):
    rows=frame(raw,TGT_CAP);wanted=[v for v in TARGETS if stage>=v[-1]]
    ck(type(rows)is list and len(rows)==len(wanted));out={}
    for i,(r,(n,a,h,h2,default,_))in enumerate(zip(rows,wanted)):
        ck(type(r)is list and len(r)==6 and type(r[0])is int and r[0]==i and prior.oid(r[1])and r[2]is True and r[3]==(h2 if h2 and stage>=164 else h)and prior.digest(r[4])and r[5]==default)
        out[n]=tuple(r[1:])
    ck(len({v[0]for v in out.values()})==len(out))
    ck(out["is_staff"][0]==ctx[0]and out["is_match_participant"][0]==ctx[1]and out["has_role"][0]==ctx[2])
    return out
def target_delta(i,b,a):
    def exact(stage,values):
        expected={n:(h2 if h2 and stage>=164 else h,df)for n,a,h,h2,df,onset in TARGETS if stage>=onset}
        ck(set(values)==set(expected))
        for k,v in values.items():ck(type(v)is tuple and len(v)==5 and prior.oid(v[0])and v[1]is True and (v[2],v[4])==expected[k] and prior.digest(v[3]))
    exact(i-1,b);exact(i,a)
    adds={163:{"get_profile_wishlist"},164:{"adaptive_feed","reserve_trade_items"}}.get(i,set())
    ck(set(a)-set(b)==adds and set(b)<=set(a))
    for n,v in b.items():
        w=a[n];ck(v[:2]==w[:2]and v[3:]==w[3:])
        ck((v[2]!=w[2])is(i==164 and n=="create_proposal"))
    ck(all(a[n][0]not in {v[0]for v in b.values()}for n in adds));return True
