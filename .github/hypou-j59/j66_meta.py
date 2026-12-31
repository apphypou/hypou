"""J66 source-only metadata contracts, exact originals 161–165."""
import hashlib,re,json,stat
import j61_shape as shape
import j63_meta as prior
import j65_meta as old
import j62_policy as policy
import j62_rte_evolution as evo
ck=prior.ck
ORDINALS=(161,162,163,164,165)
STAGES=(160,)+ORDINALS
PINS={
 161:("supabase/migrations/20260927135100_seal_legacy_chat_uploads.sql",557,"9a3be4987b14f4789d7d01d792076096dbbd9089ae3bf7478f7e044689ec723c","507ee369cbe6718d100c64ead65df3f243f2d771"),
 162:("supabase/migrations/20260928120000_cache_staff_read_authorization.sql",362,"716c3ef4c1a8ce5c712050e5c9a6585eab8401309e223d5f9dae54067b5db03c","7567cd2eb4d5a8d1458e477aa06416fc8c38d875"),
 163:("supabase/migrations/20261003190000_profile_wishlist.sql",1279,"62c7757a470f98596b0d0635401c523cc09088d8364701a83acaf921bf1b4328","edcc9bc814dfc176e1025c72dbe540e7b1ca6ed7"),
 164:("supabase/migrations/20261003210000_adaptive_swap.sql",15054,"5c23087b60b8c585055afae88f25c7899e2472d146bf50885880714ad602f3b5","d44190443cc9ec7605b2af7352643d775486da1e"),
 165:("supabase/migrations/20261003210100_feed_metrics.sql",647,"19643b9dd5aba305a1477bcd39f459e13f10f546be260ed8fad7c5c856d2ca16","f78ad5bb5656bbc0ef040a65d171781d7f90a413"),
}
def admit(i,raw):
    ck(type(i)is int and i in PINS and type(raw)is bytes)
    _,n,h,g=PINS[i]
    ck(len(raw)==n and raw.endswith(b"\n")and hashlib.sha256(raw).hexdigest()==h and hashlib.sha1(b"blob "+str(n).encode()+b"\0"+raw).hexdigest()==g)
    return raw
def read_source(root,i):
    ck(type(i)is int and i in PINS);p,n,_,_=PINS[i];f=root/p
    ck(f.resolve(strict=True)==f and stat.S_ISREG(f.lstat().st_mode) and f.stat().st_nlink==1 and f.stat().st_size==n)
    return admit(i,f.read_bytes())
DROP_STORAGE=(("storage","objects","Users can upload own chat media"),("storage","objects","Users can update own chat media"),("storage","objects","Public can view chat media"))
STAFF_KEYS=(("public","messages","Staff can view messages"),("public","items","Staff can view items"))
RES_POLICY=("public","trade_item_reservations","Participants read reserved items")
PART_TEMPLATE=("public","conversations","Match participants can view conversations")
pub=prior.pub;fn=prior.fn
ADDS={161:set(),162:set(),163:{pub("index","wishlist_items","wishlist_items_user_created_idx"),fn("get_profile_wishlist","uuid"),fn("get_profile_wishlist","uuid",True)},164:{
 pub("column","items","latitude"),pub("column","items","longitude"),pub("constraint","items","items_valid_coordinates"),
 pub("index","items","items_active_coordinates_idx"),pub("index","items","items_active_owner_missing_coordinates_idx"),pub("index","profiles","profiles_coordinates_idx"),
 pub("relation","trade_item_reservations"),pub("column","trade_item_reservations","item_id"),pub("column","trade_item_reservations","match_id"),
 pub("constraint","trade_item_reservations","trade_item_reservations_pkey"),pub("constraint","trade_item_reservations","trade_item_reservations_item_id_fkey"),
 pub("constraint","trade_item_reservations","trade_item_reservations_match_id_fkey"),pub("index","trade_item_reservations","trade_item_reservations_pkey"),
 pub("index","trade_item_reservations","trade_item_reservations_match_idx"),("policy",)+RES_POLICY,
 fn("reserve_trade_items",""),fn("reserve_trade_items","",True),fn("adaptive_feed","uuid,jsonb,integer,uuid[]"),fn("adaptive_feed","uuid,jsonb,integer,uuid[]",True),pub("trigger","matches","reserve_trade_items")},165:set()}
DELETES={i:set()for i in ORDINALS};DELETES[161]={("policy",)+k for k in DROP_STORAGE}
CHANGES={161:set(),162:{("policy",)+k for k in STAFF_KEYS},163:set(),164:{fn("create_proposal","uuid[],uuid,integer")},165:{pub("constraint","product_events","product_events_event_name_check")}}
def delta(i,b,a):
    ck(type(i)is int and i in PINS and type(b)is dict and type(a)is dict)
    ck((set(a)-set(b),set(b)-set(a),{k for k in set(b)&set(a)if b[k]!=a[k]})==(ADDS[i],DELETES[i],CHANGES[i]))
    return True
# Metadata only, never invoke any function. Existing same-run exact identities
# bind new scalar policy AST and reservations Var, comparison/cast OIDs.
CTX_SQL=b"""SELECT json_build_array(
 'public.is_staff(uuid)'::regprocedure::oid::bigint,
 'public.is_match_participant(uuid)'::regprocedure::oid::bigint,
 'public.has_role(uuid,public.app_role)'::regprocedure::oid::bigint,
 'public.items'::regclass::oid::bigint,
 'public.profiles'::regclass::oid::bigint,
 'public.conversations'::regclass::oid::bigint,
 coalesce(to_regclass('public.trade_item_reservations')::oid::bigint,0),
 (SELECT attnum FROM pg_attribute WHERE attrelid='public.conversations'::regclass AND attname='match_id' AND NOT attisdropped),
 'pg_catalog.>=(double precision,double precision)'::regoperator::oid::bigint,
 'pg_catalog.<=(double precision,double precision)'::regoperator::oid::bigint,
 'pg_catalog.float8ge(double precision,double precision)'::regprocedure::oid::bigint,
 'pg_catalog.float8le(double precision,double precision)'::regprocedure::oid::bigint,
 'pg_catalog.float8(integer)'::regprocedure::oid::bigint,
 'pg_catalog.float8'::regtype::oid::bigint,'pg_catalog.int4'::regtype::oid::bigint
 )::text;\n"""
def parse_ctx(raw,stage):
    ck(type(raw)is bytes and 1<len(raw)<512 and raw.endswith(b"\n")and raw.count(b"\n")==1)
    a=json.loads(raw);ck(type(a)is list and len(a)==15)
    ck(all(prior.oid(x)for j,x in enumerate(a)if j!=6)and (prior.oid(a[6])if stage>=164 else type(a[6])is int and a[6]==0))
    ck(1<=a[7]<=32767 and a[13:]==[701,23])
    return tuple(a)
def N(tag,**fields):return policy.Node(tag,tuple((":"+k,(v,))for k,v in fields.items()))
def G(*vals):return policy.Group("(",tuple(vals))
def fields(n,tag,expected):
    ck(isinstance(n,policy.Node) and n.tag==tag and policy.fieldset(n)==set(expected))
    ck(all(policy.field(n,k)==v for k,v in expected.items()))
def repl(n,k,v):
    ck(isinstance(n,policy.Node) and k in policy.fieldset(n))
    return policy.Node(n.tag,tuple((x,(v,)if x==":"+k else y)for x,y in n.fields))
def function(n,oid,rettype,arg):
    fields(n,"FUNCEXPR",dict(funcid=str(oid),funcresulttype=str(rettype),funcretset="false",funcvariadic="false",funcformat="0",funccollid="0",inputcollid="0",args=G(arg),location="@source-offset"))
def expected_staff(before,uid,ctx):
    out={}
    for k in STAFF_KEYS:
        r=before[k];ck(r[2]=="r" and r[3]is True and len(r[4])==1 and r[4][0]!=0 and r[6]is None and r[8]is None)
        f=r[7];sub,bare=policy.scalar_template(f,*uid)
        function(f,ctx[0],16,sub)
        changed=repl(f,"args",G(bare));q=policy.field(sub,"subselect");target=policy.one_list(policy.field(q,"targetList"))
        target=repl(repl(target,"expr",changed),"resname","is_staff")
        q=repl(q,"targetList",G(target));out[k]=repl(sub,"subselect",q)
    return out
def expected_reservation(before,ctx):
    r=before[PART_TEMPLATE];ck(r[2]=="r" and r[3]is True and r[6]is None and r[8]is None)
    f=r[7];v=policy.one_list(policy.field(f,"args"));function(f,ctx[1],16,v)
    col=evo.Col(ctx[7],"match_id",2950,"uuid",-1,0);evo.var(v,1,col)
    return repl(f,"args",G(repl(repl(v,"varattno","2"),"varattnosyn","2")))
def policy_delta(i,b,a,uid,ctx,role):
    ck(type(i)is int and i in PINS)
    if i==161:
        ck(set(b)-set(a)==set(DROP_STORAGE)and set(a)<=set(b)and all(b[k]==a[k]for k in a));return True
    if i==162:
        expected=expected_staff(b,uid,ctx)
        ck(set(a)==set(b)and all(a[k]==b[k]for k in b if k not in STAFF_KEYS))
        for k,n in expected.items():
            x,y=b[k],a[k];ck(x[:5]==y[:5] and x[4]==[role]and y[6]is None and y[8]is None and y[7]==n and type(y[5])is str and y[5]!=x[5])
        return True
    if i==164:
        ck(set(a)-set(b)=={RES_POLICY} and set(b)<=set(a)and all(a[k]==b[k]for k in b))
        r=a[RES_POLICY];ck(prior.oid(r[0]) and r[0]not in {v[0]for v in b.values()}and r[1]==ctx[6] and r[2]=="r" and r[3]is True and r[4]==[role] and type(r[5])is str and r[6]is None and r[7]==expected_reservation(b,ctx)and r[8]is None)
        return True
    ck(a==b);return True
# PostgreSQL 17 BETWEEN becomes ordered AND(>=,<=); grammar flattens the
# surrounding explicit AND before expression transform. Exact numeric
# constants are int4 Datums, then source implicit float8(int4) coercions.
def check_coordinate_ast(node,lat,lon,ctx):
    ge,le,gf,lf,cast=ctx[8:13]
    def bo(n,t,count):
        ck(isinstance(n,policy.Node)and n.tag=="BOOLEXPR"and policy.fieldset(n)=={"boolop","args","location"})
        ck(policy.field(n,"boolop")==t and policy.field(n,"location")=="@source-offset")
        z=policy.field(n,"args");ck(isinstance(z,policy.Group)and z.bracket=="(" and len(z.values)==count);return z.values
    def var(n,k):evo.var(n,1,evo.Col(k,"latitude"if k==lat else "longitude",701,"double precision",-1,0))
    def null(n,k,t):
        a=policy.field(n,"arg");var(a,k);fields(n,"NULLTEST",dict(arg=a,nulltesttype=str(t),argisrow="false",location="@source-offset"))
    def comp(n,k,value,op,func):
        a=policy.field(n,"args");ck(isinstance(a,policy.Group)and a.bracket=="("and len(a.values)==2)
        v,c=a.values;var(v,k)
        fields(n,"OPEXPR",dict(opno=str(op),opfuncid=str(func),opresulttype="16",opretset="false",opcollid="0",inputcollid="0",args=a,location="@source-offset"))
        z=policy.one_list(policy.field(c,"args"))
        fields(c,"FUNCEXPR",dict(funcid=str(cast),funcresulttype="701",funcretset="false",funcvariadic="false",funcformat="2",funccollid="0",inputcollid="0",args=G(z),location="@source-offset"))
        ck(isinstance(z,policy.Node)and z.tag=="CONST" and policy.fieldset(z)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
        ck(all(policy.field(z,x)==v for x,v in dict(consttype="23",consttypmod="-1",constcollid="0",constlen="4",constbyval="true",constisnull="false",location="@source-offset").items()))
        cv=tuple(v for k,v in z.fields if k==":constvalue");ck(len(cv)==1 and len(cv[0])==2 and cv[0][0]=="4")
        bytes_group=cv[0][1];ck(isinstance(bytes_group,policy.Group)and bytes_group.bracket=="[" and len(bytes_group.values)==8)
        vals=tuple(str(x if x<128 else x-256)for x in int(value).to_bytes(8,"little",signed=True))
        ck(bytes_group.values==vals)
    x,y=bo(node,"or",2);a,b=bo(x,"and",2);null(a,lat,0);null(b,lon,0)
    a,b,c,d=bo(y,"and",4)
    p,q=bo(a,"and",2);comp(p,lat,-90,ge,gf);comp(q,lat,90,le,lf)
    p,q=bo(b,"and",2);comp(p,lon,-180,ge,gf);comp(q,lon,180,le,lf)
    null(c,lat,1);null(d,lon,1);return True
EVENTS=("landing_viewed","signup_completed","onboarding_completed","app_opened","session_started","search_performed","item_created","item_viewed","swipe_created","favorite_created","trade_started","trade_accepted","trade_completed","message_sent","subscription_started","nps_answered","feedback_submitted","tutorial_started","tutorial_step_viewed","tutorial_completed","tutorial_skipped")
def event_gate(stage):
    vals=EVENTS if stage<165 else EVENTS[:8]+("feed_loaded",)+EVENTS[8:]
    return shape.check_in("product_events","product_events_event_name_check","event_name",vals)
