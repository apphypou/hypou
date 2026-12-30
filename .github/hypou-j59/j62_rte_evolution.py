"""HELD source-only J62 historical RTE column-evolution proposal.
Not imported by any current controller; no SQL/network/run in this module.
Only use after actual diagnostic confirms matching RTE divergence and peer review.
"""
from dataclasses import dataclass
import j62_policy as p

MATCH_COLS=(
 ("id","uuid"),("item_a_id","uuid"),("item_b_id","uuid"),
 ("user_a_id","uuid"),("user_b_id","uuid"),("status","text"),
 ("created_at","timestamp with time zone"),("updated_at","timestamp with time zone"),
 ("confirmed_by_a","boolean"),("confirmed_by_b","boolean"),
 ("cash_amount_cents","integer"),("cash_payer_user_id","uuid"),
 ("cancelled_at","timestamp with time zone"),("cancelled_by","uuid"),("cancellation_reason","text"),
)
CONV_COLS=(("id","uuid"),("match_id","uuid"),("created_at","timestamp with time zone"))
OUTER_COLS={
 "conversation_archives":((1,"user_id"),(2,"conversation_id")),
 "conversation_hype_states":((1,"conversation_id"),(2,"user_id")),
 "items":((1,"id"),),
}
# REL_17_12 pg_type.dat, pg_collation.dat, pg_operator.dat, pg_proc.dat.
# Verify actual catalog IDs too; no guessed client or project identifiers.
BUILTINS={"boolean":16,"integer":23,"text":25,"timestamp with time zone":1184,"uuid":2950}
DEFAULT_COLLATION=100
UUID_EQ=(2972,2956,16,2950,2950)
ITEM=("public","items","Match participants can view traded items")
ARCHIVES={
 ("public","conversation_archives","Conversation archive rows are visible to participants"):"using",
 ("public","conversation_archives","Participants can archive their conversations"):"check",
 ("public","conversation_archives","Participants can unarchive their conversations"):"using",
}
HYPE=("public","conversation_hype_states","Participants manage their own conversation hype state")
COL_CAP=16384
# Metadata-only bounded frame. Caller would admit this exact source in a future
# separately reviewed controller; no connection/write/execute happens here.
COL_SQL=b"""WITH wanted(n) AS (VALUES ('conversations'),('matches'),('conversation_archives'),('conversation_hype_states'),('items')), rel AS (
 SELECT c.oid,c.relname,c.relkind FROM pg_catalog.pg_class c JOIN pg_catalog.pg_namespace n ON n.oid=c.relnamespace
 JOIN wanted w ON w.n=c.relname::text WHERE n.nspname='public'
), x AS (
 SELECT json_agg(json_build_array(r.oid::bigint,r.relname::text,r.relkind::text,
 (SELECT json_agg(json_build_array(a.attnum::integer,a.attname::text,a.atttypid::bigint,
 pg_catalog.format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped)
 ORDER BY a.attnum) FROM pg_catalog.pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0))
 ORDER BY r.relname::text COLLATE "C") AS rels FROM rel r WHERE r.relname IN ('conversations','matches')
), outer_x AS (
 SELECT json_agg(json_build_array(r.oid::bigint,r.relname::text,r.relkind::text,
 (SELECT json_agg(json_build_array(a.attnum::integer,a.attname::text,a.atttypid::bigint,
 pg_catalog.format_type(a.atttypid,a.atttypmod),a.atttypmod,a.attcollation::bigint,a.attisdropped)
 ORDER BY a.attnum) FROM pg_catalog.pg_attribute a WHERE a.attrelid=r.oid AND a.attnum>0 AND
 (r.relname IN ('conversation_archives','conversation_hype_states') AND a.attnum IN (1,2)
 OR r.relname='items' AND a.attnum=1)))
 ORDER BY r.relname::text COLLATE "C") AS rels FROM rel r WHERE r.relname IN ('conversation_archives','conversation_hype_states','items')
), eq AS (
 SELECT json_build_array(o.oid::bigint,o.oprcode::oid::bigint,o.oprresult::bigint,o.oprleft::bigint,o.oprright::bigint) AS v
 FROM pg_catalog.pg_operator o JOIN pg_catalog.pg_namespace n ON n.oid=o.oprnamespace
 WHERE n.nspname='pg_catalog' AND o.oprname='=' AND o.oprleft='pg_catalog.uuid'::pg_catalog.regtype
 AND o.oprright='pg_catalog.uuid'::pg_catalog.regtype AND o.oprresult='pg_catalog.bool'::pg_catalog.regtype
 AND o.oprcode::oid='pg_catalog.uuid_eq(uuid,uuid)'::pg_catalog.regprocedure::oid
)
SELECT json_build_array((SELECT oid::bigint FROM pg_catalog.pg_roles WHERE rolname='authenticated'),
 'pg_catalog."default"'::pg_catalog.regcollation::oid::bigint,x.rels,outer_x.rels,(SELECT v FROM eq))::text FROM x CROSS JOIN outer_x;
"""
def ck(x):
    if not x:raise ValueError("held RTE column evolution mismatch")
def oid(x):return type(x) is int and 1<=x<=4294967295
@dataclass(frozen=True)
class Col:
    attnum:int
    name:str
    typ:int
    typname:str
    typmod:int
    coll:int
@dataclass(frozen=True)
class Rel:
    oid:int
    name:str
    cols:tuple
@dataclass(frozen=True)
class Catalog:
    authenticated:int
    default_coll:int
    conversations:Rel
    matches:Rel
    outers:tuple
    uuid_eq:tuple
def parse_catalog(raw):
    a=p.frame(raw,COL_CAP)
    ck(type(a) is list and len(a)==5 and oid(a[0]) and type(a[1]) is int and a[1]==DEFAULT_COLLATION and type(a[2]) is list and len(a[2])==2 and type(a[3]) is list and len(a[3])==3)
    rels=[];types={}
    for row,name,known in zip(a[2],("conversations","matches"),(CONV_COLS,MATCH_COLS)):
        ck(type(row) is list and len(row)==4 and oid(row[0]) and row[1]==name and row[2]=="r")
        cols=row[3];ck(type(cols) is list and len(cols)==len(known))
        out=[]
        for att,c,(col,typ) in zip(range(1,len(known)+1),cols,known):
            ck(type(c) is list and len(c)==7 and type(c[0]) is int and c[0]==att and c[1]==col and oid(c[2]))
            ck(c[3]==typ and type(c[4]) is int and c[4]==-1 and type(c[5]) is int and c[5]==(a[1] if typ=="text" else 0) and c[6] is False)
            ck(c[2]==BUILTINS[typ] and types.setdefault(typ,c[2])==c[2])
            out.append(Col(*c[:6]))
        rels.append(Rel(row[0],name,tuple(out)))
    outer=[]
    for row,(name,known) in zip(a[3],sorted(OUTER_COLS.items())):
        ck(type(row) is list and len(row)==4 and oid(row[0]) and row[1]==name and row[2]=="r")
        cols=row[3];ck(type(cols) is list and len(cols)==len(known))
        out=[]
        for c,(att,col) in zip(cols,known):
            ck(type(c) is list and len(c)==7 and type(c[0]) is int and c[0]==att and c[1]==col and
               type(c[2]) is int and c[2]==types["uuid"] and c[3]=="uuid" and type(c[4]) is int and c[4]==-1 and
               type(c[5]) is int and c[5]==0 and c[6] is False)
            out.append(Col(*c[:6]))
        outer.append(Rel(row[0],name,tuple(out)))
    ck(len({r.oid for r in rels+outer})==5 and len(set(types.values()))==len(types))
    eq=a[4]
    ck(type(eq) is list and len(eq)==5 and all(oid(x) for x in eq) and tuple(eq)==UUID_EQ and eq[2:]==[types["boolean"],types["uuid"],types["uuid"]])
    return Catalog(a[0],a[1],*rels,tuple(outer),tuple(eq[:3]))
def outer_rel(cat,key):
    ck(key in (ITEM,HYPE) or key in ARCHIVES)
    rs=[r for r in cat.outers if r.name==key[1]]
    ck(len(rs)==1);return rs[0]
def outer_col(cat,key,correlated):
    rel=outer_rel(cat,key)
    name=("id" if key==ITEM else "conversation_id") if correlated else "user_id"
    cols=[c for c in rel.cols if c.name==name]
    ck(len(cols)==1);return cols[0]
def checked_capture_equal(pre,post):
    ck(isinstance(pre,Catalog) and pre==post)
    return True
def fields(n,tag,want=None):
    ck(isinstance(n,p.Node) and n.tag==tag)
    d={k[1:]:p.field(n,k[1:]) for k,_ in n.fields}
    ck(len(d)==len(n.fields))
    if want is not None:ck(d==want)
    return d
def grp(xs):return p.Group("(",tuple(xs))
def listof(x):
    ck(isinstance(x,p.Group) and x.bracket=="(")
    return x.values
def intlist(n):return grp(("i",)+tuple(str(i) for i in range(1,n+1)))
def bitmap(attrs=()):return grp(("b",)+tuple(str(i+7) for i in sorted(attrs)))
def setfield(n,k,v):
    ck(isinstance(n,p.Node) and k in p.fieldset(n))
    return p.Node(n.tag,tuple((name,(v,) if name==":"+k else vals) for name,vals in n.fields))
def names(cols):return grp('"'+c.name+'"' for c in cols)
def alias(n,name,cols):
    fields(n,"ALIAS",{"aliasname":name,"colnames":names(cols) if cols else "<>"})
def relation(n,rel,rti,aliasname,count,user_alias):
    ck(1<=count<=len(rel.cols))
    d=fields(n,"RANGETBLENTRY")
    ck(set(d)=={"alias","eref","rtekind","relid","inh","relkind","rellockmode","perminfoindex","tablesample","lateral","inFromCl","securityQuals"})
    ck({k:v for k,v in d.items() if k not in ("alias","eref")}=={
      "rtekind":"0","relid":str(rel.oid),"inh":"true","relkind":"r","rellockmode":"1",
      "perminfoindex":str(rti),"tablesample":"<>","lateral":"false","inFromCl":"true","securityQuals":"<>"})
    if user_alias:alias(d["alias"],aliasname,())
    else:ck(d["alias"]=="<>")
    alias(d["eref"],aliasname,rel.cols[:count])
    return d
def var(n,rti,col,level=0):
    fields(n,"VAR",{"varno":str(rti),"varattno":str(col.attnum),"vartype":str(col.typ),
        "vartypmod":str(col.typmod),"varcollid":str(col.coll),"varnullingrels":bitmap(),
        "varlevelsup":str(level),"varnosyn":str(rti),"varattnosyn":str(col.attnum),"location":"@source-offset"})
def permission(n,rel,attrs):
    fields(n,"RTEPERMISSIONINFO",{"relid":str(rel.oid),"inh":"true","requiredPerms":"2","checkAsUser":"0",
        "selectedCols":bitmap(attrs),"insertedCols":bitmap(),"updatedCols":bitmap()})
def join_rte(n,cat,match_count):
    d=fields(n,"RANGETBLENTRY")
    ck(set(d)=={"alias","eref","rtekind","jointype","joinmergedcols","joinaliasvars","joinleftcols","joinrightcols","join_using_alias","lateral","inFromCl","securityQuals"})
    ck({k:v for k,v in d.items() if k not in ("eref","joinaliasvars")}=={
        "alias":"<>","rtekind":"2","jointype":"0","joinmergedcols":"0","joinleftcols":intlist(3),
        "joinrightcols":intlist(match_count),"join_using_alias":"<>","lateral":"false","inFromCl":"true","securityQuals":"<>"})
    cols=cat.conversations.cols+cat.matches.cols[:match_count]
    alias(d["eref"],"unnamed_join",cols)
    vars=listof(d["joinaliasvars"]);ck(len(vars)==len(cols))
    for i,(v,c) in enumerate(zip(vars,cols)):
        var(v,1 if i<3 else 2,c)
    return d
def exists_query(tree):
    # Exactly one original EXISTS; scalar uid wrappers have a distinct type.
    subs=[n for n in p.walk(tree) if n.tag=="SUBLINK" and p.field(n,"subLinkType")=="0"]
    ck(len(subs)==1);sub=subs[0]
    d=fields(sub,"SUBLINK")
    ck(set(d)=={"subLinkType","subLinkId","testexpr","operName","subselect","location"} and
       d["subLinkId"]=="0" and d["testexpr"]=="<>" and d["operName"]=="<>")
    q=d["subselect"];ck(isinstance(q,p.Node) and q.tag=="QUERY" and p.field(q,"commandType")=="1")
    return q
def ref(n,index):fields(n,"RANGETBLREF",{"rtindex":str(index)})
def uuid_eq_args(n,cat):
    d=fields(n,"OPEXPR");op,func,result=cat.uuid_eq
    ck(set(d)=={"opno","opfuncid","opresulttype","opretset","opcollid","inputcollid","args","location"})
    ck({k:v for k,v in d.items() if k!="args"}=={
      "opno":str(op),"opfuncid":str(func),"opresulttype":str(result),"opretset":"false",
      "opcollid":"0","inputcollid":"0","location":"@source-offset"})
    a=listof(d["args"]);ck(len(a)==2);return a
def verify_outer_root(tree,key,cat):
    sub=exists_query(tree)
    if key==ITEM:
        ck(tree.tag=="SUBLINK" and p.field(tree,"subselect") is sub)
    else:
        d=fields(tree,"BOOLEXPR");ck(set(d)=={"boolop","args","location"} and d["boolop"]=="and")
        args=listof(d["args"]);ck(len(args)==2)
        own,uid=uuid_eq_args(args[0],cat)
        var(own,1,outer_col(cat,key,False))
        ck(isinstance(uid,p.Node) and (uid.tag=="FUNCEXPR" or uid.tag=="SUBLINK" and p.field(uid,"subLinkType")=="4"))
        ck(isinstance(args[1],p.Node) and args[1].tag=="SUBLINK" and p.field(args[1],"subselect") is sub)
    return sub
def validate_query(q,cat,key,match_count):
    ck(key in (ITEM,HYPE) or key in ARCHIVES)
    joined=key!=ITEM
    outer=outer_col(cat,key,True)
    # Preserve all fields, allowing only the explicitly derived projection
    # nodes below. Current actual permission and direct Var references are pinned.
    rtes=listof(p.field(q,"rtable"));perms=listof(p.field(q,"rteperminfos"))
    target=p.one_list(p.field(q,"targetList"))
    td=fields(target,"TARGETENTRY")
    ck(td["resno"]=="1" and td["resjunk"]=="false" and isinstance(td["expr"],p.Node) and td["expr"].tag=="CONST")
    ck(p.field(td["expr"],"constisnull")=="false")
    jt=fields(p.field(q,"jointree"),"FROMEXPR")
    ck(set(jt)=={"fromlist","quals"})
    top=p.one_list(jt["fromlist"])
    if joined:
        ck(len(rtes)==3 and len(perms)==2)
        relation(rtes[0],cat.conversations,1,"c",3,True)
        relation(rtes[1],cat.matches,2,"m",match_count,True)
        join_rte(rtes[2],cat,match_count)
        permission(perms[0],cat.conversations,(1,2))
        permission(perms[1],cat.matches,(1,4,5))
        jd=fields(top,"JOINEXPR")
        ck(set(jd)=={"jointype","isNatural","larg","rarg","usingClause","join_using_alias","quals","alias","rtindex"})
        ck({k:v for k,v in jd.items() if k not in ("larg","rarg","quals")}=={
            "jointype":"0","isNatural":"false","usingClause":"<>","join_using_alias":"<>","alias":"<>","rtindex":"3"})
        ref(jd["larg"],1);ref(jd["rarg"],2)
        on_left,on_right=uuid_eq_args(jd["quals"],cat)
        # Source ON m.id=c.match_id, not an arbitrary join with same Var set.
        var(on_left,2,cat.matches.cols[0]);var(on_right,1,cat.conversations.cols[1])
        allowed={1:(cat.conversations,{1,2}),2:(cat.matches,{1,4,5})}
    else:
        ck(len(rtes)==1 and len(perms)==1);ref(top,1)
        relation(rtes[0],cat.matches,1,"matches",match_count,False)
        permission(perms[0],cat.matches,(2,3,4,5))
        allowed={1:(cat.matches,{2,3,4,5})}
    # No local whole-row or new-column use; actual source predicate bindings
    # retained exactly by existing prove. Skip automatic RTE alias projections.
    used=set();outer_uses=0
    expected_correlations={(1,1)} if joined else {(1,2),(1,3)}
    correlations=[]
    for op in p.walk(jt["quals"]):
        if op.tag!="OPEXPR":continue
        av=p.field(op,"args")
        # Direct outer Vars are admitted only as the right parameter of one of
        # the source-exact inner UUID equality correlation predicates.
        outer_direct=[v for v in listof(av) if isinstance(v,p.Node) and v.tag=="VAR" and p.field(v,"varlevelsup")!="0"]
        if not outer_direct:continue
        left,right=uuid_eq_args(op,cat);ck(len(outer_direct)==1 and right is outer_direct[0])
        var(right,1,outer,1)
        pair=(int(p.field(left,"varno")),int(p.field(left,"varattno")))
        ck(pair in expected_correlations)
        var(left,pair[0],allowed[pair[0]][0].cols[pair[1]-1])
        correlations.append(pair)
    ck(len(correlations)==len(expected_correlations) and set(correlations)==expected_correlations)
    for field_name,vals in q.fields:
        if field_name in (":rtable",":rteperminfos"):continue
        for x in vals:
            for n in p.walk(x):
                if n.tag!="VAR":continue
                k=int(p.field(n,"varno"));att=int(p.field(n,"varattno"));level=int(p.field(n,"varlevelsup"))
                if level==0:
                    ck(k in allowed and att in allowed[k][1])
                    var(n,k,allowed[k][0].cols[att-1]);used.add((k,att))
                else:
                    # Reject wrong source-specific relation attnum/type/
                    # collation/syntax/depth/whole-row and hidden extra reference.
                    var(n,1,outer,1);outer_uses+=1
    ck(outer_uses==len(expected_correlations) and used=={(i,a) for i,(_,attrs) in allowed.items() for a in attrs})
    return rtes
@dataclass(frozen=True)
class Context:
    catalog:Catalog
    current_join:tuple
def bind_observed_ordinal(before):
    # Prior isolated actual diagnostic: ordinal016, USING, RTE eref names.
    # POLICY_SQL sorts by C; require its exact order before using that receipt
    # as an admission constraint. Never log the resolved policy key.
    ck(type(before) is dict and len(before)>=16)
    keys=tuple(before)
    ck(keys==tuple(sorted(keys,key=lambda k:tuple(x.encode("utf8") for x in k))))
    key=keys[15]
    ck(key==ITEM or ARCHIVES.get(key)=="using")
    row=before[key]
    ck(len(row)==9 and type(row[5]) is str and "auth.uid()" in row[5] and "SELECT auth.uid()" not in row[5] and row[7] is not None and row[8] is None)
    return True
def prepare(before,cat):
    ck(isinstance(cat,Catalog) and ITEM in before and all(k in before for k in ARCHIVES))
    h=before[HYPE]
    ck(len(h)==9 and h[2]=="*" and h[3] is True and h[4]==[cat.authenticated] and h[7]==h[8] and h[7] is not None)
    ck(h[5]==h[6] and "auth.uid()" in h[5] and "SELECT auth.uid()" not in h[5])
    ck(h[1]==outer_rel(cat,HYPE).oid)
    current=validate_query(verify_outer_root(h[7],HYPE,cat),cat,HYPE,15)
    # Validate all four exact source-era raw projections before any expected
    # model can be used. No blanket repair for already different inputs.
    for key in (ITEM,*ARCHIVES):
        r=before[key];mode="using" if key==ITEM else ARCHIVES[key]
        expected_cmd="r" if key in (ITEM,("public","conversation_archives","Conversation archive rows are visible to participants")) else ("a" if mode=="check" else "d")
        j=7 if mode=="using" else 8;t=5 if mode=="using" else 6
        ck(len(r)==9 and r[2]==expected_cmd and r[3] is True and r[4]==[cat.authenticated] and r[8 if mode=="using" else 7] is None and r[6 if mode=="using" else 5] is None)
        ck(type(r[t]) is str and "auth.uid()" in r[t] and "SELECT auth.uid()" not in r[t])
        ck(r[1]==outer_rel(cat,key).oid)
        validate_query(verify_outer_root(r[j],key,cat),cat,key,10 if key==ITEM else 12)
    return Context(cat,current)
def append_exact(old,new,known_old,known_new):
    a=listof(old);b=listof(new)
    ck(len(a)==known_old and len(b)==known_new and b[:known_old]==a and known_old<known_new)
    return new
def extend_names(old,template,n0,n1):
    oe=p.field(old,"eref");te=p.field(template,"eref")
    return setfield(old,"eref",setfield(oe,"colnames",append_exact(p.field(oe,"colnames"),p.field(te,"colnames"),n0,n1)))
def expand(key,mode,tree,ctx):
    # Explicit four keys and correct single USING/CHECK field only.
    if key!=ITEM and key not in ARCHIVES:return tree
    wanted="using" if key==ITEM else ARCHIVES[key]
    if mode!=wanted:
        ck(tree is None);return tree
    ck(isinstance(ctx,Context))
    cat=ctx.catalog;joined=key!=ITEM;q=verify_outer_root(tree,key,cat)
    old=validate_query(q,cat,key,12 if joined else 10);c,m,j=ctx.current_join
    if joined:
        ck(old[0]==c)
        updated_m=extend_names(old[1],m,12,15);ck(updated_m==m)
        updated_j=extend_names(old[2],j,15,18)
        for field,old_len,new_len in (("joinaliasvars",15,18),("joinrightcols",13,16)):
            updated_j=setfield(updated_j,field,append_exact(p.field(updated_j,field),p.field(j,field),old_len,new_len))
        ck(updated_j==j)
        new_rtes=grp((old[0],updated_m,updated_j))
    else:
        updated=extend_names(old[0],m,10,15)
        relation(updated,cat.matches,1,"matches",15,False)
        new_rtes=grp((updated,))
    new_q=setfield(q,"rtable",new_rtes)
    validate_query(new_q,cat,key,15)
    # Exactly one node identity substitution, no mutation of originals.
    hits=0
    def repl(n):
        nonlocal hits
        if n is q:hits+=1;return new_q
        if isinstance(n,p.Node):return p.Node(n.tag,tuple((k,tuple(repl(x) for x in vals)) for k,vals in n.fields))
        if isinstance(n,p.Group):return p.Group(n.bracket,tuple(repl(x) for x in n.values))
        return n
    out=repl(tree);ck(hits==1)
    return out
