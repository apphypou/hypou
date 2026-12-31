"""Held #189 items policy raw Node adapter only; independent view adapter remains.
Requires exact verified same-run items relation, auth.uid uuid return OID,
private.users_blocked(uuid,uuid) stable definer bool return identity after189,
PG17.12 texteq and uuid equality operator/function bindings. Metadata only.
"""
import j62_policy as p
import j62_rte_evolution as evo
import j68_raw as raw
import j74_meta as m74
ck=evo.ck
KEY=("public","items","Anyone can view active items")
def eq(n,typ):
    if typ==2950:return m74.uuid_eq(n)
    ck(typ==25)
    d=raw.start_fields(n,"OPEXPR","opno opfuncid opresulttype opretset opcollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"opno":"98","opfuncid":"67","opresulttype":"16","opretset":"false","opcollid":"0","inputcollid":"100","location":"@source-offset"})
    return evo.listof(d["args"])
def boolean(n,verb,count):
    d=raw.start_fields(n,"BOOLEXPR","boolop args location")
    ck(d["boolop"]==verb and d["location"]=="@source-offset")
    xs=evo.listof(d["args"]);ck(len(xs)==count);return xs
def text_active(n):
    ck(type(n)is p.Node and n.tag=="CONST")
    keys={"consttype":"25","consttypmod":"-1","constcollid":"100","constlen":"-1","constbyval":"false","constisnull":"false","location":"@source-offset"}
    ck(p.fieldset(n)==set(keys)|{"constvalue"} and all(p.field(n,k)==v for k,v in keys.items()))
    # 4-byte varlena length header (10 << 2), ASCII 'active'. PG17 target little-endian.
    ck(tuple(v for k,v in n.fields if k==":constvalue")==(("10",p.Group("[",("40","0","0","0","97","99","116","105","118","101"))),))
def direct_uid(n,uid):
    p.uid_node(n,uid,2950);ck(p.field(n,"location")=="@source-offset")
def block_call(n,uid,blocked,user):
    d=raw.start_fields(n,"FUNCEXPR","funcid funcresulttype funcretset funcvariadic funcformat funccollid inputcollid args location")
    ck({k:v for k,v in d.items()if k!="args"}=={"funcid":str(blocked),"funcresulttype":"16","funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":"0","inputcollid":"0","location":"@source-offset"})
    x,y=evo.listof(d["args"]);direct_uid(x,uid);evo.var(y,1,user)
def tree(stage,n,rel,uid,blocked):
    ck(type(stage)is int and 188<=stage<=199 and type(rel)is evo.Rel and evo.oid(rel.oid)and rel.name=="items"and len(rel.cols)==23 and evo.oid(uid))
    u=rel.cols[1];status=rel.cols[10]
    ck((u.attnum,u.name,u.typ,u.typmod,u.coll)==(2,"user_id",2950,-1,0) and (status.attnum,status.name,status.typ,status.typmod,status.coll)==(11,"status",25,-1,100))
    a,b=boolean(n,"or",2)
    if stage==188:
        ck(blocked is None)
        x,y=eq(a,25);evo.var(x,1,status);text_active(y)
        x,y=eq(b,2950);sub,_=p.scalar_template(x,uid,2950);ck(sub==x);evo.var(y,1,u)
        return ("OR",("EQ","status","active"),("EQ",("scalar-select","auth.uid()"),"user_id"))
    ck(evo.oid(blocked)and blocked!=uid)
    x,y=eq(a,2950);evo.var(x,1,u);direct_uid(y,uid)
    x,y=boolean(b,"and",2)
    s,t=eq(x,25);evo.var(s,1,status);text_active(t)
    call,=boolean(y,"not",1);block_call(call,uid,blocked,u)
    return ("OR",("EQ","user_id","auth.uid()"),("AND",("EQ","status","active"),("NOT","private.users_blocked","auth.uid()","user_id")))
def parse(stage,row,rel,uid,blocked):
    ck(type(row)is tuple and len(row)==9 and evo.oid(row[0])and type(row[1])is int and row[1]==rel.oid and row[2]=="r"and row[3]is True and type(row[4])is list and len(row[4])==1 and type(row[4][0])is int and row[4][0]==0 and row[6]is None and row[8]is None and type(row[5])is str and 0<len(row[5].encode())<=4096)
    # Exact raw AST authoritative for semantics; deparse also must be captured
    # and independently validated by caller's fixed canonical grammar. Never
    # accept raw deparse from client or infer function identity from text.
    return (row[0],row[1],tree(stage,row[7],rel,uid,blocked))
def run(*args):raise ValueError("HELD raw policy projection; no actual188 or full runtime")
