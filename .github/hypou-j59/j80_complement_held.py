"""J80 held exact complement, no connector or mutation. Only physical addresses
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
import j79_complement_held as old
import j80_proposal_held as proposal
import j80_chat_routines_held as fun
import j80_chat_index_trigger_policy_held as media
OLDKEY=("policy","storage","objects",media.OLD)
def logical_keys(i):
    ck(type(i)is int and 205<=i<=209)
    out=list(old.logical_keys(205));out.append(("policy","storage","objects",media.OLD if i<209 else media.NEW))
    def fn(n,arg):
        for k in ("function","function_acl"):out.append((k,"public",n,arg))
    if i>=206:
        fn("create_proposal_with_receipt","uuid,uuid[],uuid,integer,integer[]")
        fn("get_proposal_submission_receipt","uuid")
    if i>=208:
        fn("reserve_chat_media_cleanup","text")
        out.extend((("trigger","public","messages","guard_chat_media_reference"),("trigger","storage","objects","guard_chat_media_upload"),("index","public","messages",media.INDEX)))
    if i>=209:fn("can_delete_private_chat_media","text")
    ck(len(set(out))==len(out));return tuple(out)
def logical_sql(i):
    ks=logical_keys(i)
    if not ks:return cat.frames()[0]
    text=cat._QUERY;anchor="FROM facts\n ),"
    ck(text.count(anchor)==1)
    test=" OR ".join("("+" AND ".join(n+"="+ph.lit(v)for n,v in zip(("k","s","t","x"),r))+")"for r in ks)
    return (b"SET LOCAL search_path=pg_catalog;\n"+text.replace(anchor,"FROM facts WHERE NOT ("+test+")\n ),").encode(),cat._CAP)
def baseline(oldframe,newframe,policy):
    ck(type(oldframe)is tuple and type(newframe)is tuple and len(oldframe)==len(newframe)==8)
    ck(oldframe[:3]==newframe[:3]and oldframe[5:]==newframe[5:])
    ck(OLDKEY in oldframe[4]and OLDKEY not in newframe[4]and {k:v for k,v in oldframe[4].items()if k!=OLDKEY}==newframe[4])
    # Old policy independently typed and exact physical edge witness. Only
    # its exact outgoing dependency/role rows leave the complement.
    k,n,s=media.edges(policy);ck(len(k)==1 and len(n)==4 and len(s)==1)
    removals={"policy":1,"dependency":len(n),"shared_dependency":len(s)}
    b,a=oldframe[3],newframe[3];ck(len(b)==len(a)and tuple(q[0]for q in b)==tuple(q[0]for q in a))
    for x,y in zip(b,a):
        if x[0]in removals:ck(x[1]==y[1]+removals[x[0]]and x[2]!=y[2])
        else:ck(x==y)
    return True
