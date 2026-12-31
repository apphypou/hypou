"""Held #171 source-only inventory metadata verification, no SQL execution.
Requires independently successful same-run #170, sterile owner context, exact
prior raw-policy receipts, and peer-reviewed controller before activation.
"""
from dataclasses import dataclass
import re
import j62_policy as p
import j62_rte_evolution as evo
import j63_meta as prior
import j68_raw as raw
ck=prior.ck
TABLES=("items","match_items","trade_item_reservations")
UUID=2950;TEXT=25;INT=23;TIME=1184;FLOAT=701;COLL=100
TYPES={UUID:("uuid",0),TEXT:("text",COLL),INT:("integer",0),TIME:("timestamp with time zone",0),FLOAT:("double precision",0)}
ITEMS=(("id",UUID),("user_id",UUID),("name",TEXT),("description",TEXT),("category",TEXT),("market_value",INT),("condition",TEXT),("location",TEXT),("margin_up",INT),("margin_down",INT),("status",TEXT),("created_at",TIME),("updated_at",TIME),("deleted_at",TIME),("moderation_reason",TEXT),("moderation_reason_code",TEXT),("moderation_model",TEXT),("moderated_at",TIME),("latitude",FLOAT),("longitude",FLOAT))
MATCH=(("id",UUID),("match_id",UUID),("user_id",UUID),("item_id",UUID),("side",TEXT),("created_at",TIME))
RES=(("item_id",UUID),("match_id",UUID))
OLD=(ITEMS,MATCH,RES)
OLD_FLAGS=(
 ((True,"gen_random_uuid()"),(True,None),(True,None),(False,None),(True,None),(True,"0"),(False,"'used'::text"),(False,None),(True,"15"),(True,"10"),(True,"'pending_moderation'::text"),(True,"now()"),(True,"now()"),(False,None),(False,None),(False,None),(False,None),(False,None),(False,None),(False,None)),
 ((True,"gen_random_uuid()"),(True,None),(True,None),(True,None),(True,None),(True,"now()")),
 ((True,None),(True,None)),
)
NEW=((("stock_quantity",INT),("reserved_quantity",INT),("available_quantity",INT)),(("quantity",INT),),(("quantity",INT),))
CHECKS=("items_stock_bounds","match_items_quantity_check","trade_item_reservations_quantity_check")
PKEY="trade_item_reservations_pkey"
# All synthetic DML only within same controller transaction; exact predecessor
# sterile checks must remain in place. No app routine or trigger invocation.
SAFETY=(
 "current_user='postgres' AND current_setting('session_replication_role')='origin' AND current_setting('standard_conforming_strings')='on'",
 "EXISTS(SELECT 1 FROM pg_roles WHERE rolname='postgres' AND NOT rolsuper AND rolbypassrls)",
 "NOT EXISTS(SELECT 1 FROM public.items) AND NOT EXISTS(SELECT 1 FROM public.matches) AND NOT EXISTS(SELECT 1 FROM public.match_items) AND NOT EXISTS(SELECT 1 FROM public.trade_item_reservations)",
 "NOT EXISTS(SELECT 1 FROM public.item_images) AND NOT EXISTS(SELECT 1 FROM public.item_videos) AND NOT EXISTS(SELECT 1 FROM public.conversations) AND NOT EXISTS(SELECT 1 FROM public.messages) AND NOT EXISTS(SELECT 1 FROM storage.objects)",
 "NOT EXISTS(SELECT 1 FROM pg_trigger WHERE tgenabled IN ('O','A') AND (tgtype::integer&1)=0 AND ((tgrelid='public.items'::regclass AND (tgtype::integer&16)<>0) OR (tgrelid='public.trade_item_reservations'::regclass AND (tgtype::integer&12)<>0)))",
 "NOT EXISTS(SELECT 1 FROM pg_rewrite WHERE ev_class IN ('public.items'::regclass,'public.trade_item_reservations'::regclass))",
 "NOT EXISTS(SELECT 1 FROM pg_constraint WHERE contype='f' AND confrelid='public.trade_item_reservations'::regclass)",
)
PRE_DROP=(
 "(SELECT count(*)=1 FROM pg_constraint WHERE conrelid='public.trade_item_reservations'::regclass AND conname='trade_item_reservations_pkey' AND contype='p' AND conkey=ARRAY[1]::smallint[])",
 "NOT EXISTS(SELECT 1 FROM pg_constraint c JOIN pg_depend d ON d.refclassid='pg_constraint'::regclass AND d.refobjid=c.oid WHERE c.conrelid='public.trade_item_reservations'::regclass AND c.conname='trade_item_reservations_pkey' AND NOT(d.classid='pg_class'::regclass AND d.objid=c.conindid AND d.objsubid=0 AND d.refobjsubid=0 AND d.deptype='i'))",
 "NOT EXISTS(SELECT 1 FROM pg_constraint c JOIN pg_depend d ON d.refclassid='pg_class'::regclass AND d.refobjid=c.conindid WHERE c.conrelid='public.trade_item_reservations'::regclass AND c.conname='trade_item_reservations_pkey')",
)
def groups(stage):
    ck(type(stage)is int and stage in (170,171))
    return SAFETY+(PRE_DROP if stage==170 else ())
# Query exact physical attribute/default/constraint/index metadata. Existing
# rows bind full catalog fingerprints, save for source-proven items heap
# rewrite clearing only atthasmissing and attmissingval.
CAT_SQL=b"""WITH wanted(i,n) AS (VALUES (0,'items'),(1,'match_items'),(2,'trade_item_reservations')),
rels AS (SELECT w.i,c.* FROM wanted w JOIN pg_class c ON c.relnamespace='public'::regnamespace AND c.relname=w.n),
opclass AS (SELECT c.oid::bigint o FROM pg_opclass c JOIN pg_am a ON a.oid=c.opcmethod
 WHERE c.opcnamespace='pg_catalog'::regnamespace AND c.opcname='uuid_ops' AND a.amname='btree' AND c.opcintype='uuid'::regtype AND c.opcdefault AND c.opckeytype=0)
SELECT json_build_array('postgres'::regrole::oid::bigint,'public'::regnamespace::oid::bigint,(SELECT o FROM opclass),
(SELECT json_agg(json_build_array(r.i,r.oid::bigint,r.relname::text,r.relkind::text,r.relowner::bigint,r.relrowsecurity,r.relforcerowsecurity,r.relreplident::text,r.relnatts,
(SELECT json_agg(json_build_array(
 a.attnum,a.attname::text,a.atttypid::bigint,format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped,
 a.attnotnull,a.atthasdef,a.attgenerated::text,a.attidentity::text,a.atthasmissing,a.attmissingval::text,a.attacl::text,a.attoptions,
 a.attlen,a.attbyval,a.attalign::text,a.attstorage::text,a.attcompression::text,a.attndims,a.attcacheoff,a.attislocal,a.attinhcount,a.attstattarget,a.attfdwoptions,
 encode(sha256(convert_to(to_jsonb(a)::text,'UTF8')),'hex'),
 encode(sha256(convert_to((to_jsonb(a)-'atthasmissing'-'attmissingval')::text,'UTF8')),'hex'),
 d.oid::bigint,d.adbin::text,pg_get_expr(d.adbin,d.adrelid,false),CASE WHEN d.oid IS NULL THEN NULL ELSE encode(sha256(convert_to(to_jsonb(d)::text,'UTF8')),'hex') END
 ) ORDER BY a.attnum) FROM pg_attribute a LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum WHERE a.attrelid=r.oid AND a.attnum>0),
(SELECT json_agg(json_build_array(
 c.conname::text,c.oid::bigint,c.contype::text,c.connamespace::bigint,c.conrelid::bigint,c.contypid::bigint,c.conindid::bigint,c.conparentid::bigint,c.confrelid::bigint,
 c.condeferrable,c.condeferred,c.convalidated,c.conislocal,c.coninhcount,c.connoinherit,c.conkey,c.confkey,c.confupdtype::text,c.confdeltype::text,c.confmatchtype::text,
 c.conpfeqop IS NULL,c.conppeqop IS NULL,c.conffeqop IS NULL,c.confdelsetcols IS NULL,c.conexclop IS NULL,c.conbin::text,pg_get_expr(c.conbin,c.conrelid,false),
 encode(sha256(convert_to(to_jsonb(c)::text,'UTF8')),'hex')
 ) ORDER BY c.conname COLLATE "C") FROM pg_constraint c WHERE c.conrelid=r.oid),
(SELECT json_agg(json_build_array(
 k.relname::text,k.oid::bigint,k.relkind::text,k.relowner::bigint,k.relnamespace::bigint,k.relam::bigint,i.indrelid::bigint,i.indnatts,i.indnkeyatts,i.indisunique,i.indnullsnotdistinct,
 i.indisprimary,i.indisexclusion,i.indimmediate,i.indisclustered,i.indisvalid,i.indcheckxmin,i.indisready,i.indislive,i.indisreplident,
 i.indkey::smallint[],ARRAY(SELECT u::bigint FROM unnest(i.indclass::oid[])u),ARRAY(SELECT u::bigint FROM unnest(i.indcollation::oid[])u),i.indoption::smallint[],i.indexprs::text,i.indpred::text,
 encode(sha256(convert_to(to_jsonb(i)::text,'UTF8')),'hex')
 ) ORDER BY k.relname COLLATE "C") FROM pg_index i JOIN pg_class k ON k.oid=i.indexrelid WHERE i.indrelid=r.oid)
) ORDER BY r.i) FROM rels r))::text;
"""
CAT_CAP=131072
@dataclass(frozen=True)
class Table:
    header:tuple
    attributes:tuple
    constraints:dict
    indexes:dict
@dataclass(frozen=True)
class Inventory:
    stage:int
    owner:int
    schema:int
    opclass:int
    tables:tuple
def integer(v):return type(v)is int
def uint(v):return integer(v)and 0<=v<=4294967295
def digest(v):return prior.digest(v)
def version(v):
    ck(type(v)is list and len(v)==1 and type(v[0])is str and re.fullmatch(r"pg_attver=[1-9][0-9]{0,19}",v[0])is not None)
    n=int(v[0][10:]);ck(0<n<=18446744073709551615);return n
def col_schema(i,n,typ):
    text,coll=TYPES[typ];return evo.Col(i,n,typ,text,-1,coll)
def col(r):
    return evo.Col(*r[:6])
def parse_attribute(row,pos,name,typ,stage,table):
    ck(type(row)is list and len(row)==32 and integer(row[0]) and row[0]==pos and row[1]==name and integer(row[2]) and row[2]==typ)
    ck(row[3]==TYPES[typ][0] and integer(row[4]) and row[4]==-1 and integer(row[5])and row[5]==TYPES[typ][1] and row[6]is False)
    ck(type(row[7])is bool and type(row[8])is bool and type(row[9])is str and row[10]=="" and type(row[11])is bool and row[13]is None)
    ck(row[11]==(row[12]is not None)and (row[12]is None or type(row[12])is str))
    v=version(row[14]);ck(integer(row[15]) and type(row[16])is bool and type(row[17])is str and type(row[18])is str and type(row[19])is str and integer(row[20]) and row[20]==0 and integer(row[21])and row[21]==-1 and row[22]is True and integer(row[23])and row[23]==0)
    ck(row[24]is None and row[25]is None and digest(row[26])and digest(row[27]))
    if row[8]:ck(prior.oid(row[28])and type(row[29])is str and row[29]and type(row[30])is str and row[30]and digest(row[31]))
    else:ck(row[28:]==[None,None,None,None])
    if stage==171 and table==0:ck(row[11]is False and row[12]is None)
    if pos<=len(OLD[table]):
        notnull,expr=OLD_FLAGS[table][pos-1]
        ck(row[9]=="" and row[7]is notnull and row[8]is(expr is not None)and row[30]==expr)
        return v
    ck(stage==171 and typ==INT and row[15:22]==[4,True,"i","p","",0,-1])
    generated=table==0 and name=="available_quantity"
    ck(row[7]is(not generated)and row[8]is True and row[9]==("s"if generated else ""))
    ck(row[11]is(table!=0)and row[12]==("{1}"if table!=0 else None))
    if generated:
        ck(row[30]=="(stock_quantity - reserved_quantity)");subtract(p.parse_node(row[29]))
    else:
        value=0 if name=="reserved_quantity"else 1
        ck(row[30]==str(value));const(p.parse_node(row[29]),value)
    return v
def const(n,value):
    ck(type(value)is int and value in(0,1,9999))
    ck(isinstance(n,p.Node)and n.tag=="CONST"and p.fieldset(n)=={"consttype","consttypmod","constcollid","constlen","constbyval","constisnull","location","constvalue"})
    want=dict(consttype="23",consttypmod="-1",constcollid="0",constlen="4",constbyval="true",constisnull="false",location="@source-offset")
    ck(all(p.field(n,k)==v for k,v in want.items()))
    cv=tuple(v for k,v in n.fields if k==":constvalue");ck(len(cv)==1 and len(cv[0])==2 and cv[0][0]=="4"and isinstance(cv[0][1],p.Group)and cv[0][1].bracket=="[")
    expected=tuple(str(x if x<128 else x-256)for x in value.to_bytes(8,"little",signed=True))
    ck(cv[0][1].values==expected)
def op(n,oid,fn,ret):
    a=p.field(n,"args");ck(isinstance(a,p.Group)and a.bracket=="("and len(a.values)==2)
    evo.fields(n,"OPEXPR",{"opno":str(oid),"opfuncid":str(fn),"opresulttype":str(ret),"opretset":"false","opcollid":"0","inputcollid":"0","args":a,"location":"@source-offset"})
    return a.values
def variable(n,att,name):evo.var(n,1,col_schema(att,name,INT))
def subtract(n):
    a,b=op(n,555,181,INT);variable(a,21,"stock_quantity");variable(b,22,"reserved_quantity")
def bool_and(n):
    a=p.field(n,"args");ck(isinstance(a,p.Group)and a.bracket=="("and len(a.values)==2)
    evo.fields(n,"BOOLEXPR",{"boolop":"and","args":a,"location":"@source-offset"});return a.values
def bounds(n,att,name,low,high):
    x,y=bool_and(n);a,b=op(x,525,150,16);variable(a,att,name);const(b,low)
    a,b=op(y,523,149,16);variable(a,att,name)
    if type(high)is int:const(b,high)
    else:ck(high=="stock_quantity");variable(b,21,"stock_quantity")
def constraint_expr(table,node):
    if table==0:
        x,y=bool_and(node);bounds(x,21,"stock_quantity",0,9999);bounds(y,22,"reserved_quantity",0,"stock_quantity")
    else:bounds(node,7 if table==1 else 3,"quantity",1,9999)
def parse_constraint(row,rel,schema):
    ck(type(row)is list and len(row)==28 and type(row[0])is str and row[0]and prior.oid(row[1])and row[2]in("c","p","u","f","x"))
    ck(all(uint(x)for x in row[3:9])and row[3]==schema and row[4]==rel and row[5]==0 and row[7]==0)
    ck(all(type(x)is bool for x in row[9:13]+[row[14]]+row[20:25])and integer(row[13])and row[13]==0 and row[12]is True)
    ck(type(row[15])is list and 1<=len(row[15])<=32 and all(integer(x)and 1<=x<=32767 for x in row[15]))
    ck((row[16]is None or type(row[16])is list)and all(type(x)is str for x in row[17:20])and (row[25]is None or type(row[25])is str)and (row[26]is None or type(row[26])is str)and digest(row[27]))
    return tuple(row)
def check_new_constraint(table,row,rel,schema):
    ck(row[0]==CHECKS[table]and row[2]=="c"and row[3:9]==(schema,rel,0,0,0,0)and row[9:15]==(False,False,True,True,0,False))
    ck(row[15]==([21,22]if table==0 else [7]if table==1 else [3])and row[16:25]==(None," "," "," ",True,True,True,True,True))
    text="(((stock_quantity >= 0) AND (stock_quantity <= 9999)) AND ((reserved_quantity >= 0) AND (reserved_quantity <= stock_quantity)))" if table==0 else "((quantity >= 1) AND (quantity <= 9999))"
    ck(type(row[25])is str and bool(row[25]) and row[26]==text)
    constraint_expr(table,p.parse_node(row[25]))
def parse_index(row,rel,owner,schema):
    ck(type(row)is list and len(row)==27 and type(row[0])is str and row[0]and prior.oid(row[1])and row[2]=="i")
    ck(all(prior.oid(x)for x in row[3:7])and row[3]==owner and row[4]==schema and row[6]==rel)
    ck(integer(row[7])and integer(row[8])and 1<=row[8]<=row[7]<=32 and all(type(x)is bool for x in row[9:20]))
    ck(all(type(x)is list for x in row[20:24]) and len(row[20])==row[7] and len(row[21])==len(row[22])==len(row[23])==row[8])
    ck(all(integer(x)and 0<=x<=32767 for x in row[20])and all(prior.oid(x)for x in row[21])and all(uint(x)for x in row[22])and all(integer(x)for x in row[23]))
    ck((row[24]is None or type(row[24])is str)and(row[25]is None or type(row[25])is str)and digest(row[26]))
    return tuple(row)
def primary(stage,c,i,rel,owner,schema,uuid_opclass):
    width=1 if stage==170 else 2;key=list(range(1,width+1))
    ck(c[0]==i[0]==PKEY and c[2]=="p"and c[3:9]==(schema,rel,0,i[1],0,0))
    ck(c[9:15]==(False,False,True,True,0,True)and c[15]==key and c[16:27]==(None," "," "," ",True,True,True,True,True,None,None))
    ck(i[2:9]==("i",owner,schema,403,rel,width,width))
    ck(i[9:20]==(True,False,True,False,True,False,True,False,True,True,False))
    ck(i[20:26]==(key,[uuid_opclass]*width,[0]*width,[0]*width,None,None))
def parse_catalog(frame,stage):
    ck(type(stage)is int and stage in(170,171))
    a=p.frame(frame,CAT_CAP);ck(type(a)is list and len(a)==4 and all(prior.oid(x)for x in a[:3])and type(a[3])is list and len(a[3])==3)
    owner,schema,opc=a[:3];tables=[]
    for k,r in enumerate(a[3]):
        ck(type(r)is list and len(r)==12 and integer(r[0])and r[0]==k and prior.oid(r[1])and r[2]==TABLES[k] and r[3]=="r"and prior.oid(r[4])and r[4]==owner and r[5]is True and r[6]is False and r[7]==("d"if k==2 else "f"))
        cols=OLD[k]+(NEW[k]if stage==171 else ())
        ck(integer(r[8])and r[8]==len(cols)and type(r[9])is list and len(r[9])==len(cols))
        versions=[parse_attribute(v,i,n,t,stage,k)for i,((n,t),v)in enumerate(zip(cols,r[9]),1)]
        ck(all(x<=y for x,y in zip(versions,versions[1:])))
        if stage==171:
            cut=len(OLD[k]);ck(all(x<y for x,y in zip(versions[cut-1:],versions[cut:])))
        ck(type(r[10])is list and 1<=len(r[10])<=64 and type(r[11])is list and 1<=len(r[11])<=64)
        con={};ind={}
        for c in r[10]:
            v=parse_constraint(c,r[1],schema);ck(v[0]not in con);con[v[0]]=v
        for i in r[11]:
            v=parse_index(i,r[1],owner,schema);ck(v[0]not in ind);ind[v[0]]=v
        ck((CHECKS[k]in con)==(stage==171))
        if stage==171:check_new_constraint(k,con[CHECKS[k]],r[1],schema)
        if k==2:
            ck(PKEY in con and PKEY in ind and set(n for n,v in con.items()if v[2]=="p")=={PKEY})
            primary(stage,con[PKEY],ind[PKEY],r[1],owner,schema,opc)
        tables.append(Table(tuple(r[:9]),tuple(tuple(x)for x in r[9]),con,ind))
    ck(len({t.header[1]for t in tables})==3)
    def ids(seq):return [x for t in tables for x in seq(t)]
    for v in (ids(lambda t:[a[28]for a in t.attributes if a[28]is not None]),ids(lambda t:[c[1]for c in t.constraints.values()]),ids(lambda t:[i[1]for i in t.indexes.values()])):ck(len(set(v))==len(v))
    return Inventory(stage,owner,schema,opc,tuple(tables))
def delta(before,after):
    ck(isinstance(before,Inventory)and isinstance(after,Inventory)and (before.stage,after.stage)==(170,171)and (before.owner,before.schema,before.opclass)==(after.owner,after.schema,after.opclass))
    old_defs=set();new_defs=[];old_cons=set();new_cons=[];old_indexes=set();new_indexes=[];new_versions=[]
    for k,(b,a)in enumerate(zip(before.tables,after.tables)):
        n=len(OLD[k]);ck(b.header[:8]==a.header[:8] and b.header[8]+len(NEW[k])==a.header[8])
        ck(len(b.attributes)==n and len(a.attributes)==n+len(NEW[k]))
        for x,y in zip(b.attributes,a.attributes[:n]):
            if k==0:
                # PostgreSQL finish_heap_swap clears only missing metadata.
                ck(y[11]is False and y[12]is None and x[:11]==y[:11]and x[13:26]==y[13:26]and x[27:]==y[27:])
            else:ck(x==y)
        old_defs.update(x[28]for x in b.attributes if x[28]is not None)
        new_defs.extend(x[28]for x in a.attributes[n:]);new_versions.extend(version(x[14])for x in a.attributes[n:])
        ck(set(a.constraints)-set(b.constraints)=={CHECKS[k]}and not(set(b.constraints)-set(a.constraints)))
        changed={v for v in b.constraints if b.constraints[v]!=a.constraints[v]};ck(changed==({PKEY}if k==2 else set()))
        old_cons.update(v[1]for v in b.constraints.values());new_cons.append(a.constraints[CHECKS[k]][1])
        ck(set(a.indexes)==set(b.indexes));changed={v for v in b.indexes if b.indexes[v]!=a.indexes[v]};ck(changed==({PKEY}if k==2 else set()))
        old_indexes.update(v[1]for v in b.indexes.values())
        if k==2:new_cons.append(a.constraints[PKEY][1]);new_indexes.append(a.indexes[PKEY][1])
    ck(all(x not in old_defs for x in new_defs)and len(new_defs)==len(set(new_defs))==5)
    ck(all(x not in old_cons for x in new_cons)and len(new_cons)==len(set(new_cons))==4)
    ck(len(new_indexes)==1 and new_indexes[0]not in old_indexes)
    ck(all(x<y for x,y in zip(new_versions,new_versions[1:]))and len(new_versions)==5)
    return True
def historical_context(ctx,stage,inv):
    # Existing #167 raw policy trees were parsed at exactly items width20.
    # Do not widen the raw parser or modify any policy. Bind full new current
    # catalog to independent inventory, then reconstruct only old valid prefix.
    ck(isinstance(ctx,raw.Context)and isinstance(inv,Inventory)and inv.stage==stage and type(stage)is int and stage in(170,171))
    ck(type(ctx.rels)is dict and set(ctx.rels)=={"i","m","v","objects"} and type(ctx.functions)is dict and type(ctx.operators)is dict)
    rel=ctx.rels["i"];tab=inv.tables[0]
    ck(rel.oid==tab.header[1]and rel.name=="items"and tuple(rel.cols)==tuple(col(v)for v in tab.attributes))
    ck(tuple(rel.cols)==tuple(col_schema(i,n,t)for i,(n,t)in enumerate(ITEMS+(NEW[0]if stage==171 else ()),1)))
    if stage==170:return ctx
    rels=dict(ctx.rels);rels["i"]=evo.Rel(rel.oid,rel.name,rel.cols[:len(ITEMS)])
    return raw.Context(rels,ctx.functions,ctx.operators)

def catalog_sets():
    add={("column","public",TABLES[i],n)for i in range(3)for n,_ in NEW[i]}|{("constraint","public",TABLES[i],CHECKS[i])for i in range(3)}
    change={("constraint","public","trade_item_reservations",PKEY),("index","public","trade_item_reservations",PKEY)}
    ck(len(add)==8 and len(change)==2);return add,set(),change
