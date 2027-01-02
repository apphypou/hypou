"""J82 held exact complement, no connector or mutation. Only physical addresses
already independently typed by table/routine/trigger/policy witnesses are filtered.
At 201 the projection must be byte-identical to the existing J78 base.
"""
import j78_complement_held as prior
import j61_catalog as cat
import j77_typed_held as m
import j77_pg_metadata_held as ph
ck=prior.ck
CLASSES=(1255,1259,1247,2606,2620,3256)
def keys_ok(keys):
    ck(type(keys)is frozenset and len(keys)<=73 and all(type(k)is tuple and len(k)==3 and type(k[0])is int and k[0]in CLASSES and m.oid(k[1])and type(k[2])is int and k[2]==0 for k in keys))
    return keys
def clause(keys,c,o):
    return "("+" OR ".join("("+c+"="+str(k[0])+"::oid AND "+o+"="+str(k[1])+"::oid)"for k in sorted(keys))+")" if keys else "false"
def specific(keys,c,o):
    ids=sorted(k[1]for k in keys if k[0]==c)
    return o+" IN("+",".join(str(i)+"::oid"for i in ids)+")" if ids else "false"
def stmt(keys):
    keys_ok(keys)
    if not keys:return prior.QUERY
    fields={"attribute":(1259,"a.attrelid"),"class":(1259,"c.oid"),"function":(1255,"p.oid"),"index":(1259,"i.indexrelid"),"constraint":(2606,"a.oid"),"type":(1247,"a.oid"),"trigger":(2620,"a.oid"),"policy":(3256,"a.oid")}
    def filter_query(k,q):
        if k in fields:
            c,o=fields[k];head,where=q.split(" WHERE ",1);return head+" WHERE ("+where+") AND NOT ("+specific(keys,c,o)+")"
        if k=="dependency":return q+" AND NOT "+clause(keys,"d.classid","d.objid")+" AND NOT "+clause(keys,"d.refclassid","d.refobjid")
        if k=="shared_dependency":return q+" AND NOT "+clause(keys,"d.classid","d.objid")
        return q
    def arm(k,q):
        return ("SELECT '"+k+"'::text k,count(*)::bigint n,encode(sha256(convert_to(COALESCE(string_agg(x.h,'' ORDER BY x.h COLLATE \"C\"),''),'UTF8')),'hex') h FROM (SELECT encode(sha256(convert_to(v.a::text,'UTF8')),'hex') AS h FROM ("+filter_query(k,q)+")v(a)) x")
    return (prior.HEAD+" SELECT json_agg(json_build_array(k,n,h) ORDER BY k COLLATE \"C\")::text FROM ("+" UNION ALL ".join(arm(k,q)for k,q in prior.BASE)+") u;\n").encode("ascii")
import j81_complement_held as prior81
import j82_item_media_held as item
def fnkey(sig,kind="function"):
 n,args=sig.split("(",1);schema,name=n.split(".");return (kind,schema,name,args[:-1])
OLDKEYS=tuple(fnkey(n)for n in(item.NORM,item.IMG,item.VID))
def logical_keys(i):
    ck(type(i)is int and 212<=i<=216)
    out=list(prior81.logical_keys(212))+list(OLDKEYS)
    if i>=213:
        out.extend((fnkey(item.RESERVE),fnkey(item.RESERVE,"function_acl"),("trigger","storage","objects",item.GUARD)))
    ck(len(set(out))==len(out));return tuple(out)
def logical_sql(i):
    ks=logical_keys(i);text=cat._QUERY;anchor="FROM facts\n ),";ck(text.count(anchor)==1)
    test=" OR ".join("("+" AND ".join(n+"="+ph.lit(v)for n,v in zip(("k","s","t","x"),r))+")"for r in ks)
    return (b"SET LOCAL search_path=pg_catalog;\n"+text.replace(anchor,"FROM facts WHERE NOT ("+test+")\n ),").encode()),cat._CAP
def baseline(oldframe,newframe,receipt):
    ck(type(oldframe)is tuple and type(newframe)is tuple and len(oldframe)==len(newframe)==8 and receipt.stage==212)
    ck(oldframe[:3]==newframe[:3]and oldframe[5:]==newframe[5:])
    ck(set(OLDKEYS)<=set(oldframe[4])and not(set(OLDKEYS)&set(newframe[4]))and {k:v for k,v in oldframe[4].items()if k not in OLDKEYS}==newframe[4])
    keys,n,s=receipt.dependencies;ck(keys==frozenset({(1255,r[1],0)for r in receipt.functions}|{(3256,r.oid,0)for r in receipt.policies})and len(keys)==5 and len(receipt.functions)==3 and len(receipt.policies)==2)
    removals={"function":3,"policy":2,"dependency":len(n),"shared_dependency":len(s)}
    b,a=oldframe[3],newframe[3];ck(len(b)==len(a)and tuple(x[0]for x in b)==tuple(x[0]for x in a))
    for x,y in zip(b,a):
        if x[0]in removals:ck(x[1]==y[1]+removals[x[0]]and x[2]!=y[2])
        else:ck(x==y)
    return True
def run(*_):raise ValueError("Held until actual212 and exact full same-run closure")
