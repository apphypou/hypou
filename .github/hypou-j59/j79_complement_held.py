"""J79 held exact complement, no connector or mutation. Only physical addresses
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
    ck(type(keys)is frozenset and len(keys)<=64 and all(type(k)is tuple and len(k)==3 and type(k[0])is int and k[0]in CLASSES and m.oid(k[1])and type(k[2])is int and k[2]==0 for k in keys))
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
def logical_keys(i):
    ck(type(i)is int and 201<=i<=205)
    out=[]
    def fn(n,arg):
        for k in ("function","function_acl"):out.append((k,"public",n,arg))
    if i>=202:
        fn("queue_staged_avatar_cleanup","")
        out.append(("trigger","storage","objects","queue_staged_avatar_cleanup"))
    if i>=203:
        fn("reserve_avatar_cleanup","text")
        out.append(("trigger","public","profiles","guard_avatar_publication"))
    if i>=204:out.append(("trigger","storage","objects","guard_retired_avatar_upload"))
    if i>=205:out.append(("policy","storage","objects","Avatar deletion requires server cleanup"))
    return tuple(out)
def logical_sql(i):
    ks=logical_keys(i)
    if not ks:return cat.frames()[0]
    text=cat._QUERY;anchor="FROM facts\n ),"
    ck(text.count(anchor)==1)
    test=" OR ".join("("+" AND ".join(n+"="+ph.lit(v)for n,v in zip(("k","s","t","x"),r))+")"for r in ks)
    return (b"SET LOCAL search_path=pg_catalog;\n"+text.replace(anchor,"FROM facts WHERE NOT ("+test+")\n ),").encode(),cat._CAP)
def run(*_):raise ValueError("Held until same-run raw201 bridge and full typed closure")
