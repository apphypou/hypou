"""Held independent PG17 read-only deparse grammar for target items policy and
public_profiles. Not SQL execution or a general SQL parser. Accepts only
known operators, casts, qualified identifiers, the exact scalar subquery
shape and exact typed ordered source expression. Whitespace/structural
parentheses are parsed, never removed by regex; no operand commutation.
Actual PG deparse must be bound to this parser by reviewed capture.
"""
import re
def ck(x):
    if x is not True:raise ValueError("held deparse mismatch")
KEYS=frozenset(("SELECT","FROM","WHERE","AS","CASE","WHEN","THEN","ELSE","END","OR","AND","NOT","NULL"))
TOKEN=re.compile(r"[A-Za-z_][A-Za-z0-9_]*|'[^'\r\n\\]*'|::|~~|\|\||[(),.=;]|[ \t\r\n]+")
def lex(s):
    ck(type(s)is str and 0<len(s.encode())<=32768)
    parts=TOKEN.findall(s);ck("".join(parts)==s)
    out=[]
    for p in parts:
        if p.isspace():continue
        if p.upper()in KEYS:p=p.upper()
        out.append(p)
    ck(0<len(out)<=4096);return out
def col(n):return ("column",n)
def text(x):return ("cast",("text",x),"text")
def nul():return ("cast",("null",),"text")
def call(n,*args):return ("call",n)+args
def bop(n,a,b):return (n,a,b)
class Parser:
    def __init__(self,s):self.t=lex(s);self.i=0
    def peek(self):return self.t[self.i]if self.i<len(self.t)else None
    def eat(self,t):
        if self.peek()!=t:return False
        self.i+=1;return True
    def need(self,t):ck(self.eat(t))
    def get(self):
        p=self.peek();ck(p is not None);self.i+=1;return p
    def name(self):
        n=self.get();ck(re.fullmatch("[a-z_][a-z0-9_]*",n)is not None and n.upper()not in KEYS)
        if self.eat("."):
            m=self.get();ck(re.fullmatch("[a-z_][a-z0-9_]*",m)is not None and m.upper()not in KEYS);n+="."+m
        return n
    def paren(self,depth):
        ck(depth<=20)
        if self.peek()=="SELECT":v=self.subquery(depth+1)
        else:v=self.expr(0,depth+1)
        self.need(")");return v
    def subquery(self,depth):
        self.need("SELECT")
        v=self.expr(0,depth+1)
        if self.eat("AS"):self.need("uid");return ("scalar_uid",v)
        self.need("FROM");table=self.name();self.need("WHERE");where=self.expr(0,depth+1)
        return ("scalar_read",v,table,where)
    def leaf(self,depth):
        ck(depth<=20)
        if self.eat("("):v=self.paren(depth)
        elif self.eat("NOT"):v=("NOT",self.expr(3,depth+1))
        elif self.eat("CASE"):
            self.need("WHEN");w=self.expr(0,depth+1);self.need("THEN");a=self.expr(0,depth+1);self.need("ELSE");b=self.expr(0,depth+1);self.need("END");v=("case",w,a,b)
        elif self.eat("NULL"):v=("null",)
        elif self.peek() is not None and self.peek().startswith("'"):
            w=self.get();ck(w.endswith("'"));v=("text",w[1:-1])
        else:
            n=self.name()
            if self.eat("("):
                args=[]
                if not self.eat(")"):
                    args.append(self.expr(0,depth+1))
                    while self.eat(","):args.append(self.expr(0,depth+1))
                    self.need(")")
                v=call(n,*args)
            else:v=col(n)
        while self.eat("::"):
            self.need("text");v=("cast",v,"text")
        return v
    def expr(self,prec=0,depth=0):
        ck(depth<=20)
        weights={"OR":1,"AND":2,"=":4,"~~":4,"||":5}
        a=self.leaf(depth)
        while self.peek() in weights and weights[self.peek()]>=prec:
            op=self.get();b=self.expr(weights[op]+1,depth+1);a=bop(op,a,b)
        return a
    def finish(self):ck(self.peek()is None)
C=("id","user_id","display_name","avatar_url","bio","location","created_at","updated_at","onboarding_completed")
uid=call("auth.uid")
def policy(stage,s):
    ck(type(stage)is int and 188<=stage<=199);p=Parser(s);v=p.expr();p.finish()
    if stage==188:want=bop("OR",bop("=",col("status"),text("active")),bop("=",("scalar_uid",uid),col("user_id")))
    else:want=bop("OR",bop("=",col("user_id"),uid),bop("AND",bop("=",col("status"),text("active")),("NOT",call("private.users_blocked",uid,col("user_id")))))
    ck(v==want);return True
def wanted_case():
    rr=call("rtrim",col("runtime_settings.value"),text("/"))
    prefix=bop("||",rr,text("/storage/v1/object/public/avatars/"))
    origin=("scalar_read",prefix,"public.runtime_settings",bop("=",col("runtime_settings.name"),text("storage_public_origin")))
    avat=col("profile_directory.avatar_url")
    return ("case",bop("~~",avat,bop("||",origin,text("%"))),avat,nul())
def view(stage,s):
    ck(type(stage)is int and 188<=stage<=199);p=Parser(s);p.need("SELECT")
    for i,n in enumerate(C):
        if i:p.need(",")
        v=p.expr()
        if n=="avatar_url"and stage>=189:
            ck(v==wanted_case());p.need("AS");p.need("avatar_url")
        else:ck(v==col("profile_directory."+n))
    p.need("FROM");ck(p.name()=="public.profile_directory")
    if stage>=189:
        p.need("WHERE");ck(p.expr()==("NOT",call("private.users_blocked",uid,col("profile_directory.user_id"))))
    p.need(";");p.finish();return True
def run(*args):raise ValueError("HELD deparse grammar; no runtime")
