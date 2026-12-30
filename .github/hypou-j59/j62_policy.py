"""J62 strict PostgreSQL 17.12 stored-policy tree comparison.
No SQL execution, no deparse-string equivalence or lossy semantic normalization.
"""
import json,re
from dataclasses import dataclass
LIMIT=1048576
def ck(x):
    if not x: raise ValueError("J62 policy HOLD")
@dataclass(frozen=True)
class Node:
    tag:str
    fields:tuple
@dataclass(frozen=True)
class Group:
    bracket:str
    values:tuple
def toks(s):
    ck(type(s) is str and 0<len(s.encode())<LIMIT and "\x00" not in s)
    out=[];i=0
    while i<len(s):
        if s[i] in " \n\t":i+=1;continue
        if s[i] in "{}()":out.append(s[i]);i+=1;continue
        j=i
        while i<len(s) and s[i] not in " \n\t{}()":
            if s[i]=="\\":
                ck(i+1<len(s));i+=2
            else:i+=1
        ck(i>j);out.append(s[j:i])
        ck(len(out)<200000)
    return out
_FIELD=re.compile(r":[A-Za-z_][A-Za-z_0-9]*\Z")
_TAG=re.compile(r"[A-Z][A-Z0-9_]*\Z")
_INT=re.compile(r"-?[0-9]{1,10}\Z")
def parse_node(s):
    if s is None:return None
    tokens=toks(s);i=0
    def value(depth):
        nonlocal i
        ck(i<len(tokens) and depth<=100);t=tokens[i];i+=1
        if t=="{":
            ck(i<len(tokens) and _TAG.fullmatch(tokens[i]))
            tag=tokens[i];i+=1;fields=[];names=set()
            while i<len(tokens) and tokens[i]!="}":
                key=tokens[i];i+=1
                ck(_FIELD.fullmatch(key) and key not in names)
                names.add(key);vs=[]
                while i<len(tokens) and tokens[i]!="}" and not _FIELD.fullmatch(tokens[i]):
                    vs.append(value(depth+1))
                ck(bool(vs))
                # Parse offsets are the only excluded values; require exact field
                # presence and numeric shape. Query's stmt_* are source offsets.
                if key==":location" or (tag=="QUERY" and key in (":stmt_location",":stmt_len")):
                    ck(len(vs)==1 and type(vs[0]) is str and _INT.fullmatch(vs[0]))
                    vs=["@source-offset"]
                fields.append((key,tuple(vs)))
            ck(i<len(tokens) and tokens[i]=="}");i+=1
            ck(bool(fields));return Node(tag,tuple(fields))
        if t=="(" or t=="[":
            end=")" if t=="(" else "]";vs=[]
            while i<len(tokens) and tokens[i]!=end:vs.append(value(depth+1))
            ck(i<len(tokens) and tokens[i]==end);i+=1
            return Group(t,tuple(vs))
        ck(t not in ("}",")","]") and not _FIELD.fullmatch(t))
        return t
    root=value(0);ck(i==len(tokens) and isinstance(root,Node))
    return root
def field(n,k):
    ck(isinstance(n,Node))
    rows=tuple(v for key,v in n.fields if key==":"+k)
    ck(len(rows)==1 and len(rows[0])==1);return rows[0][0]
def fieldset(n):
    ck(isinstance(n,Node));return {k[1:] for k,_ in n.fields}
def walk(v):
    if isinstance(v,Node):
        yield v
        for _,vals in v.fields:
            for x in vals:yield from walk(x)
    elif isinstance(v,Group):
        for x in v.values:yield from walk(x)
def one_list(x):
    ck(isinstance(x,Group) and x.bracket=="(" and len(x.values)==1)
    return x.values[0]
def uid_node(f,oid,uuid):
    ck(isinstance(f,Node) and f.tag=="FUNCEXPR")
    ck(fieldset(f)=={"funcid","funcresulttype","funcretset","funcvariadic","funcformat","funccollid","inputcollid","args","location"})
    expected={"funcid":str(oid),"funcresulttype":str(uuid),"funcretset":"false","funcvariadic":"false","funcformat":"0","funccollid":"0","inputcollid":"0","args":"<>"}
    ck(all(field(f,k)==v for k,v in expected.items()))
def quiet(_label):pass
def scalar_template(tree,oid,uuid,emit=quiet):
    # Prior #147 source-exact RLS shape separately verified in this same DB.
    # Its scalar SubLink template must also satisfy exact no-FROM/no-filter/no-
    # extra-target/no-aggregation/no-lock/no-limit structure.
    emit("template_sublink")
    subs=[n for n in walk(tree) if n.tag=="SUBLINK"];ck(len(subs)==1);sub=subs[0]
    ck(fieldset(sub)=={"subLinkType","subLinkId","testexpr","operName","subselect","location"})
    ck(all(field(sub,k)==v for k,v in {"subLinkType":"4","subLinkId":"0","testexpr":"<>","operName":"<>"}.items()))
    emit("template_query_tag")
    q=field(sub,"subselect");ck(isinstance(q,Node) and q.tag=="QUERY")
    # PG17 Query includes these exact read/write fields; queryId is read_write_ignore.
    flags=("hasAggs","hasWindowFuncs","hasTargetSRFs","hasSubLinks","hasDistinctOn","hasRecursive","hasModifyingCTE","hasForUpdate","hasRowSecurity","isReturn","groupDistinct")
    empties=("utilityStmt","cteList","rtable","rteperminfos","mergeActionList","mergeJoinCondition","onConflict","returningList","groupClause","groupingSets","havingQual","windowClause","distinctClause","sortClause","limitOffset","limitCount","rowMarks","setOperations","constraintDeps","withCheckOptions")
    fixed={"commandType":"1","querySource":"0","resultRelation":"0","mergeTargetRelation":"0","override":"0","limitOption":"0"}
    # REL_17_12 analyze.c transformStmt sets canSetTag=true. The false
    # argument to parse_sub_analyze is locked_from_parent, not canSetTag.
    emit("template_query_fields")
    ck(fieldset(q)==set(flags)|set(empties)|set(fixed)|{"canSetTag","jointree","targetList","stmt_location","stmt_len"})
    emit("template_query_values")
    ck(all(field(q,k)=="false" for k in flags) and all(field(q,k)=="<>" for k in empties) and all(field(q,k)==v for k,v in fixed.items()))
    emit("template_can_set_tag")
    ck(field(q,"canSetTag")=="true")
    emit("template_jointree")
    j=field(q,"jointree");ck(isinstance(j,Node) and j.tag=="FROMEXPR" and fieldset(j)=={"fromlist","quals"} and field(j,"fromlist")=="<>" and field(j,"quals")=="<>")
    emit("template_target")
    t=one_list(field(q,"targetList"));ck(isinstance(t,Node) and t.tag=="TARGETENTRY")
    ck(fieldset(t)=={"expr","resno","resname","ressortgroupref","resorigtbl","resorigcol","resjunk"})
    ck(all(field(t,k)==v for k,v in {"resno":"1","resname":"uid","ressortgroupref":"0","resorigtbl":"0","resorigcol":"0","resjunk":"false"}.items()))
    emit("template_function")
    f=field(t,"expr");uid_node(f,oid,uuid)
    return sub,f
def occurrences(text):
    """Validate every raw replace match is a complete call outside literals."""
    ck(type(text) is str and 0<len(text.encode())<LIMIT and "\x00" not in text)
    needle="auth.uid()";hits=[];i=0
    # pg_get_expr emits standard SQL single/double quotes; fail closed for
    # dollar quoting or backslash-escape ambiguity, or comment markers.
    while i<len(text):
        ch=text[i]
        if ch in ("'",'"'):
            q=ch;j=i;i+=1
            while i<len(text):
                if text[i]=="\\":raise ValueError("J62 policy quoted escape HOLD")
                if text[i]==q:
                    if i+1<len(text) and text[i+1]==q:i+=2;continue
                    i+=1;break
                i+=1
            else:raise ValueError("J62 policy quote HOLD")
            ck(needle not in text[j:i] and "SELECT auth.uid()" not in text[j:i]);continue
        ck(ch!="\\" and ch!="$" and text[i:i+2] not in ("--","/*","*/"))
        if text.startswith(needle,i):
            before=text[i-1:i];after=text[i+len(needle):i+len(needle)+1]
            ck(not before or not (before.isalnum() or before in "_.$"))
            ck(not after or not (after.isalnum() or after in "_.$"))
            hits.append(i);i+=len(needle);continue
        i+=1
    ck(len(hits)==text.count(needle))
    return len(hits)
def replace_uid(tree,sub,func,oid):
    """Insert exact same-run SubLink only for direct uid FuncExpr nodes.
    Query.hasSubLinks reflects new immediate sublink in that query, never an
    arbitrary ignored AST field. All other nodes, fields and ordering compare.
    """
    def rec(v):
        if isinstance(v,Node):
            if v.tag=="FUNCEXPR" and field(v,"funcid")==str(oid):
                ck(v==func)
                return sub,1,True
            fs=[];count=0;local=False
            for k,vals in v.fields:
                vs=[]
                for x in vals:
                    n,c,p=rec(x);vs.append(n);count+=c;local=local or p
                fs.append((k,tuple(vs)))
            if v.tag=="QUERY":
                ck(field(v,"hasSubLinks") in ("true","false"))
                if local:fs=[(k,("true",) if k==":hasSubLinks" else vals) for k,vals in fs]
                local=False
            return Node(v.tag,tuple(fs)),count,local
        if isinstance(v,Group):
            a=[];count=0;pending=False
            for x in v.values:
                y,c,p=rec(x);a.append(y);count+=c;pending=pending or p
            return Group(v.bracket,tuple(a)),count,pending
        return v,0,False
    n,c,_=rec(tree);return n,c
POLICY_SQL="""WITH p AS (
 SELECT v.schemaname::text,v.tablename::text,v.policyname::text,
        pol.oid::bigint AS policy_oid,c.oid::bigint AS rel_oid,pol.polcmd::text,pol.polpermissive,
        pol.polroles::bigint[] AS polroles,v.qual,v.with_check,
        pol.polqual::text AS polqual,pol.polwithcheck::text AS polwithcheck
 FROM pg_catalog.pg_policies v JOIN pg_catalog.pg_namespace n ON n.nspname=v.schemaname
 JOIN pg_catalog.pg_class c ON c.relnamespace=n.oid AND c.relname=v.tablename
 JOIN pg_catalog.pg_policy pol ON pol.polrelid=c.oid AND pol.polname=v.policyname
 WHERE v.schemaname IN ('public','auth','storage')
), x AS (
 SELECT json_agg(json_build_array(p.schemaname,p.tablename,p.policyname,p.policy_oid,p.rel_oid,p.polcmd,p.polpermissive,p.polroles,p.qual,p.with_check,p.polqual,p.polwithcheck)
  ORDER BY p.schemaname COLLATE "C",p.tablename COLLATE "C",p.policyname COLLATE "C")::text AS body FROM p
)
SELECT CASE WHEN octet_length(body) < 1048575 THEN body ELSE 'HOLD' END FROM x;
"""
UID_SQL=b"SELECT json_build_array(p.oid::bigint,p.prorettype::bigint) FROM pg_catalog.pg_proc p WHERE p.oid=pg_catalog.to_regprocedure('auth.uid()') AND p.prorettype='uuid'::pg_catalog.regtype AND p.pronargs=0 AND NOT p.proretset AND p.provolatile='s';\n"
def frame(b,cap):
    ck(type(b) is bytes and 1<len(b)<cap and b.endswith(b"\n") and b.count(b"\n")==1)
    return json.loads(b)
def parse_rows(b):
    rows=frame(b,LIMIT);ck(type(rows) is list and 1<=len(rows)<=512);out={}
    for r in rows:
        ck(type(r) is list and len(r)==12 and all(type(x) is str and 0<len(x)<=128 for x in r[:3]))
        key=tuple(r[:3]);ck(key not in out and key[0] in ("public","auth","storage"))
        ck(all(type(x) is int and 0<x<=4294967295 for x in r[3:5]))
        ck(r[5] in ("r","a","w","d","*") and type(r[6]) is bool and type(r[7]) is list and 1<=len(r[7])<=32 and all(type(x) is int and 0<=x<=4294967295 for x in r[7]) and len(set(r[7]))==len(r[7]))
        for sql,tree in ((r[8],r[10]),(r[9],r[11])):
            ck((sql is None)==(tree is None))
            if sql is not None:ck(type(sql) is str and type(tree) is str and 0<len(sql.encode())<LIMIT and 0<len(tree.encode())<LIMIT)
        out[key]=tuple(r[3:8])+(r[8],r[9],parse_node(r[10]),parse_node(r[11]))
    ck(tuple(out)==tuple(sorted(out,key=lambda k:tuple(x.encode('utf8') for x in k))))
    return out
def read(s,emit=quiet):
    emit("post_read_uid")
    s.write(UID_SQL);oid=frame(s.line(128),128)
    ck(type(oid) is list and len(oid)==2 and all(type(x) is int and 0<x<=4294967295 for x in oid))
    emit("post_read_frame")
    s.write(POLICY_SQL.encode());raw=s.line(LIMIT)
    if raw==b"HOLD\n":
        emit("post_read_oversize_hold");ck(False)
    emit("post_read_parse")
    return tuple(oid),parse_rows(raw)
def plan(before,oid,catalog,emit=quiet):
    # Exact four source-bound historical RTE expansions only. Bind the prior
    # actual ordinal016 USING diagnostic to the current same-run PRE keyset.
    from j62_rte_evolution import bind_observed_ordinal,prepare,expand
    emit("evolution_ordinal")
    ck(bind_observed_ordinal(before) is True)
    emit("evolution_template")
    ctx=prepare(before,catalog)
    # Exact #147 policy already wrapped and unchanged by #153 condition.
    k=("public","ai_consent_receipts","Users read their AI consent receipts")
    emit("template_row")
    row=before[k];ck(row[2]=="r" and row[3] is True and row[6] is None and row[8] is None)
    emit("template_deparse")
    ck(type(row[5]) is str and "SELECT auth.uid()" in row[5] and occurrences(row[5])==1)
    sub,func=scalar_template(row[7],*oid,emit=emit)
    emit("policy_fields")
    expected={};affected=set()
    phase="policy_row_hold"
    try:
        for key,r in before.items():
            phase="policy_row_hold"
            ck(len(r)==9)
            a=[]
            for mode,text,tree in (("using",r[5],r[7]),("check",r[6],r[8])):
                phase="policy_row_hold"
                eligible=key[0]=="public" and text is not None and "auth.uid()" in text and "SELECT auth.uid()" not in text
                if not eligible:a.append(tree);continue
                phase="policy_lexical_hold"
                n=occurrences(text);ck(n>0)
                # Prevent double-wrapping any existing scalar template whose SQL
                # spelling fails the migration skip condition.
                phase="policy_wrapped_hold"
                ck(not any(x==sub for x in walk(tree)))
                phase="policy_transform_hold"
                transformed,count=replace_uid(tree,sub,func,oid[0])
                phase="policy_count_hold"
                ck(count==n)
                phase="policy_rte_evolution_hold"
                transformed=expand(key,mode,transformed,ctx)
                a.append(transformed);affected.add(key)
            expected[key]=(r[:5],tuple(a))
        phase="policy_affected_hold"
        ck(affected and k not in affected)
    except Exception:
        emit(phase)
        raise
    return expected,affected
# Diagnostics classify only a fixed, metadata-free enum of the first unequal
# exact AST field. Nothing from the raw policy/key/value is emitted. An AST
# mismatch ALWAYS fails; this is not normalization or an acceptance rule.
AST_REASONS=frozenset(("rte_eref_cols","rte_eref","rte_alias","rte_permissions","rte_relation","var_syntax","var_semantic","query_has_sublinks","query_targetlist","query_other","target_entry","sublink","func_callformat","func","operator","boolean","const","node_shape","field_directory","group_shape","null_shape","other"))
def ast_reason(expected,actual):
    ck(expected!=actual)
    def category(path,fallback):
        # RTE alias metadata or derived column-name list; distinguish actual
        # relation/permission/variable binding changes. Do not output names.
        if ("RANGETBLENTRY",":eref") in path:
            return "rte_eref_cols" if ("ALIAS",":colnames") in path else "rte_eref"
        if ("RANGETBLENTRY",":alias") in path:return "rte_alias"
        if ("QUERY",":rteperminfos") in path or any(t=="RTEPERMISSIONINFO" for t,_ in path):return "rte_permissions"
        for tag,key in reversed(path):
            if tag=="RANGETBLENTRY":return "rte_relation"
            if tag=="VAR":return "var_syntax" if key in (":varnosyn",":varattnosyn") else "var_semantic"
            if tag=="QUERY":
                if key==":hasSubLinks":return "query_has_sublinks"
                if key==":targetList":return "query_targetlist"
                return "query_other"
            if tag=="TARGETENTRY":return "target_entry"
            if tag=="SUBLINK":return "sublink"
            if tag=="FUNCEXPR":return "func_callformat" if key==":funcformat" else "func"
            if tag in ("OPEXPR","SCALARARRAYOPEXPR","DISTINCTEXPR","NULLIFEXPR","ROWCOMPAREEXPR"):return "operator"
            if tag=="BOOLEXPR":return "boolean"
            if tag=="CONST":return "const"
        return fallback
    def first(x,y,path):
        ck(x!=y and len(path)<=100)
        if x is None or y is None:return category(path,"null_shape")
        if type(x) is not type(y):return category(path,"node_shape")
        if isinstance(x,Node):
            if x.tag!=y.tag:return category(path,"node_shape")
            if tuple(k for k,_ in x.fields)!=tuple(k for k,_ in y.fields):
                return category(path+((x.tag,":field_directory"),),"field_directory")
            for (k,a),(_,b) in zip(x.fields,y.fields):
                if a==b:continue
                q=path+((x.tag,k),)
                if len(a)!=len(b):return category(q,"field_directory")
                return next(first(v,w,q) for v,w in zip(a,b) if v!=w)
        elif isinstance(x,Group):
            if x.bracket!=y.bracket or len(x.values)!=len(y.values):return category(path,"group_shape")
            return next(first(v,w,path) for v,w in zip(x.values,y.values) if v!=w)
        return category(path,"other")
    r=first(expected,actual,());ck(r in AST_REASONS);return r
def prove(before,after,oid,catalog,emit=quiet):
    emit("post_plan_repeat")
    want,affected=plan(before,oid,catalog)
    emit("post_policy_keyset")
    ck(set(before)==set(after))
    emit("post_policy_compare")
    for ordinal,(key,r) in enumerate(after.items(),1):
        def hold(label):
            # Stable SQL C-collation order; ordinal only, never key or identifier.
            ck(1<=ordinal<=512)
            emit("post_policy_ordinal_%03d"%ordinal)
            emit(label);ck(False)
        fields,ast=want[key]
        if r[:5]!=fields:
            hold("post_policy_identity_hold")
        for j,name,exp in ((7,"using",ast[0]),(8,"check",ast[1])):
            if r[j]!=exp:
                hold("post_"+name+"_ast_"+ast_reason(exp,r[j])+"_hold")
        if key not in affected:
            if before[key]!=r:hold("post_policy_unchanged_hold")
        else:
            # If a field wasn't rewritten, its deparse must be exactly unchanged.
            for i,j in ((5,7),(6,8)):
                if r[j]==before[key][j] and r[i]!=before[key][i]:
                    hold("post_policy_deparse_hold")
    return {("policy",)+key for key in affected}
