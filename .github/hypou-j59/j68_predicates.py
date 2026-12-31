"""J68 source-only exact semantic deparse proof for the two #167 policies.
Bounded allowlisted grammar; no SQL emission, policy execution, or actual DB.
Source-pinned expressions from the wrapper-only derivative have one semantics;
only PostgreSQL 17 canonical spelling/coercion changes are admitted.
"""
import re
from j63_meta import ck
# No generic quoted identifiers or arbitrary SQL tokens. Only the known
# PostgreSQL deparse spelling for SQL keyword-shaped pg_catalog.right.
LEX=re.compile(r"""\s*(?:(::|<>|\|\||=|~|[(),.\[\]])|('(?:[^']|'')*')|("right")|([A-Za-z_][A-Za-z_0-9]*)|([0-9]+))""")
NAMES={"objects":("storage","objects"),"i":("public","items"),"m":("public","item_images"),"v":("public","item_videos")}
# Exact intersection of known source-referenced columns with each relation.
# The runtime controller must bind this map independently against pg_attribute.
REFS=frozenset(("id","user_id","status","item_id","image_url","video_url","thumbnail_url","bucket_id","name"))
COLS={
 "objects":frozenset(("id","bucket_id","name")),
 "i":frozenset(("id","user_id","status","name")),
 "m":frozenset(("id","item_id","image_url")),
 "v":frozenset(("id","item_id","user_id","video_url","thumbnail_url")),
}
ITEM_UUID_RE="^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
PATH_RE=r"^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$"
LITERALS=frozenset(("item-images","item-videos","/","/item-images/","/item-videos/","pending_moderation","rejected","deleted",ITEM_UUID_RE,PATH_RE))
def tokenize(s):
    ck(type(s)is str and 1<=len(s)<=16000)
    out=[];pos=0
    while pos<len(s):
        if s[pos:].isspace():break
        m=LEX.match(s,pos);ck(m is not None)
        t=next(v for v in m.groups()if v is not None)
        out.append(t if t.startswith(("'",'"'))else t.lower());pos=m.end()
        ck(len(out)<=2048)
    ck(len(out)>0);return tuple(out)
def node(op,*args):return (op,)+args
def bool_node(op,left,right):
    # PostgreSQL gram.y makeAndExpr/makeOrExpr flatten same ordered op.
    # Never reorder, drop, or regroup unlike operators.
    ck(op in ("and","or"))
    return (op,)+tuple(left[1:]if left[0]==op else (left,))+tuple(right[1:]if right[0]==op else (right,))
def literal(val):return ("literal",val)
def col(alias,name):return ("col",alias,name)
def num(v):return ("num",v)
def call(name,*args):return ("call",name)+args
def cast(expr,typ):return ("cast",expr,typ)
def eq(a,b):return ("=",a,b)
def neq(a,b):return ("<>",a,b)
def concat(*v):
    ck(len(v)>=2);result=v[0]
    for a in v[1:]:result=("||",result,a)
    return result
def AND(*v):
    ck(len(v)>=2);result=v[0]
    for a in v[1:]:result=bool_node("and",result,a)
    return result
def OR(*v):
    ck(len(v)>=2);result=v[0]
    for a in v[1:]:result=bool_node("or",result,a)
    return result
def IN(a,*vals):return ("in",a,tuple(literal(v)for v in vals))
def NOTIN(a,*vals):return ("notin",a,tuple(literal(v)for v in vals))
def scalar(fn):return ("scalar",fn)
def exists(alias,expr):return ("exists",alias,expr)
def bind(ref,scopes):
    ck(type(scopes)is tuple and scopes[0]=="objects" and len(set(scopes))==len(scopes))
    if len(ref)==1:
        # Unqualified names resolve to the nearest actual relation exposing
        # that column; checked against the exact source-bound map above.
        n=ref[0];matches=[a for a in reversed(scopes)if n in COLS[a]];ck(len(matches)>0);return col(matches[0],n)
    if len(ref)==2 and ref[0] in scopes:
        a,n=ref;ck(n in COLS[a]);return col(a,n)
    # Original SQL explicitly references storage.objects.name/bucket_id.
    if len(ref)==3 and ref[:2]==NAMES["objects"]:
        ck(ref[2] in COLS["objects"]);return col("objects",ref[2])
    ck(False)
FUNCTIONS={
 ("auth","uid"):("auth.uid",0),
 ("public","is_staff"):("public.is_staff",1),
 ("storage","foldername"):("storage.foldername",1),
}
for _n,_argc in (("split_part",3),("right",2),("length",1)):
    for _p in ((_n,),("pg_catalog",_n)):
        FUNCTIONS[_p]=("pg_catalog."+_n,_argc)
class Parser:
    def __init__(self,s):self.t=tokenize(s);self.i=0;self.depth=0
    def peek(self):return self.t[self.i]if self.i<len(self.t)else ""
    def pop(self):
        a=self.peek();ck(type(a)is str and len(a)>0);self.i+=1;return a
    def take(self,t):ck(self.pop()==t)
    def match(self,t):
        if self.peek()==t:self.i+=1;return True
        return False
    def ident(self):
        v=self.pop();ck(re.fullmatch(r"[a-z_][a-z_0-9]*",v)is not None or v=='"right"');r=[v.strip('"')]
        while self.match("."):
            v=self.pop();ck(re.fullmatch(r"[a-z_][a-z_0-9]*",v)is not None or v=='"right"');r.append(v.strip('"'));ck(len(r)<=3)
        return tuple(r)
    def expr(self,scopes):
        self.depth+=1;ck(self.depth<=48)
        try:
            v=self.and_(scopes)
            while self.match("or"):v=bool_node("or",v,self.and_(scopes))
            return v
        finally:self.depth-=1
    def and_(self,scopes):
        v=self.compare(scopes)
        while self.match("and"):v=bool_node("and",v,self.compare(scopes))
        return v
    def values(self,scopes,end):
        out=[self.postfix(scopes)]
        while self.match(","):out.append(self.postfix(scopes));ck(len(out)<=4)
        self.take(end);ck(all(v[0]=="literal"for v in out));return tuple(out)
    def compare(self,scopes):
        a=self.concat_(scopes);t=self.peek()
        if t in ("in","not"):
            if self.match("not"):self.take("in");op="notin"
            else:self.take("in");op="in"
            self.take("(");return (op,a,self.values(scopes,")"))
        if t in ("=","<>","~"):
            self.pop()
            if self.peek()in("any","all"):
                ck((t,self.pop())in(("=","any"),("<>","all")));self.take("(");self.take("array");self.take("[");v=self.values(scopes,"]");self.take(")")
                return ("in"if t=="="else"notin",a,v)
            return (t,a,self.concat_(scopes))
        return a
    def concat_(self,scopes):
        v=self.postfix(scopes)
        while self.match("||"):v=("||",v,self.postfix(scopes))
        return v
    def typ(self):
        path=self.ident()
        ck(path in (("text",),("uuid",),("pg_catalog","text"),("pg_catalog","uuid")))
        return path[-1]
    def postfix(self,scopes):
        v=self.atom(scopes);literal_cast=False
        while True:
            if self.match("["):
                self.take("1");self.take("]");v=("subscript",v,1)
            elif self.match("::"):
                t=self.typ()
                if v[0]=="literal":
                    # Every source literal in this policy is an unknown
                    # string resolved in an exact text function/operator
                    # context; only that one source-proven coercion removed.
                    ck(not literal_cast and t=="text"and v[1]in LITERALS);literal_cast=True
                else:v=cast(v,t)
            else:return v
    def atom(self,scopes):
        if self.match("("):
            if self.peek()=="select":
                x=self.scalar_query(scopes);self.take(")");return x
            x=self.expr(scopes);self.take(")");return x
        if self.match("exists"):
            self.take("(");v=self.exists_query(scopes);self.take(")");return v
        if self.match("case"):
            self.take("when");x=self.expr(scopes);self.take("then");y=self.expr(scopes)
            if self.match("else"):
                # CASE transform supplies a typed null when absent.
                self.take("null");self.take("::");ck(self.typ()=="uuid")
            self.take("end");return ("case",x,y)
        p=self.peek()
        if p.startswith("'"):
            self.pop();ck(p[-1]=="'"and p[1:-1]in LITERALS);return literal(p[1:-1])
        if p in ("1","2"):
            self.pop();return num(int(p))
        ref=self.ident()
        if self.match("("):
            ck(ref in FUNCTIONS);fn,argc=FUNCTIONS[ref];args=[]
            for j in range(argc):
                if j:self.take(",")
                args.append(self.expr(scopes))
            self.take(")");return call(fn,*args)
        return bind(ref,scopes)
    def scalar_query(self,scopes):
        self.take("select");v=self.expr(scopes)
        ck(v in (call("auth.uid"),call("public.is_staff",call("auth.uid"))))
        alias="uid"if v[1]=="auth.uid"else"is_staff"
        if self.match("as"):self.take(alias)
        return scalar(v)
    def exists_query(self,scopes):
        self.take("select");self.take("1");self.take("from");rel=self.ident()
        if self.match("as"):pass
        a=self.pop();ck(a in ("i","m","v")and a not in scopes)
        ck(rel in (NAMES[a],(NAMES[a][1],)))
        self.take("where");v=self.expr(scopes+(a,));return exists(a,v)
    def parse(self):
        v=self.expr(("objects",));ck(self.i==len(self.t)and self.depth==0);return v
# Entire source predicate, independently fixed typed structure. No partial
# match, aggregate counts, free-form string replacement or hazard fallback.
B=col("objects","bucket_id");N=col("objects","name");I=col("i","id")
UID=scalar(call("auth.uid"));STAFF=scalar(call("public.is_staff",call("auth.uid")))
def SPLIT(i):return call("pg_catalog.split_part",N,literal("/"),num(i))
ITEM=("case",("~",SPLIT(2),literal(ITEM_UUID_RE)),cast(SPLIT(2),"uuid"))
IMAGES=IN(B,"item-images","item-videos")
def PATH(n):return concat(literal(n),N)
def RIGHT(a,path):return eq(call("pg_catalog.right",a,call("pg_catalog.length",path)),path)
READ_IMAGE=exists("m",AND(eq(col("m","item_id"),I),eq(B,literal("item-images")),RIGHT(col("m","image_url"),PATH("/item-images/"))))
READ_VIDEO=exists("v",AND(eq(col("v","item_id"),I),OR(
    AND(eq(B,literal("item-videos")),RIGHT(col("v","video_url"),PATH("/item-videos/"))),
    RIGHT(col("v","thumbnail_url"),concat(literal("/"),B,literal("/"),N)))))
READ_ITEM=exists("i",AND(eq(I,ITEM),NOTIN(col("i","status"),"pending_moderation","rejected"),OR(READ_IMAGE,READ_VIDEO)))
READ=AND(IMAGES,OR(eq(("subscript",call("storage.foldername",N),1),cast(UID,"text")),STAFF,READ_ITEM))
WRITE=OR(NOTIN(B,"item-images","item-videos"),exists("i",AND(eq(I,ITEM),eq(col("i","user_id"),UID),
    eq(SPLIT(1),cast(col("i","user_id"),"text")),("~",N,literal(PATH_RE)),neq(col("i","status"),literal("deleted")))))
def exact(expr,kind):
    ck(kind in ("read","write"));check=READ if kind=="read"else WRITE
    ck(Parser(expr).parse()==check);return True
