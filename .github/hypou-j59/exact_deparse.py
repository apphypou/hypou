"""Narrow source-specific PostgreSQL deparse validation for #54 + #58.
NOT a general SQL parser; recognizes only the reviewed expression grammar.
Never runs queries or emits SQL.
"""
import re,json
class Mismatch(ValueError): pass
def require(x):
    if not x: raise Mismatch('deparse mismatch')
TOKEN=re.compile(r"\s*(?:(::|->>|=|[(),.;])|('(?:[^']|'')*')|([A-Za-z_][A-Za-z_0-9]*)|([0-9]+))")
def tokenize(s):
    require(type(s) is str and len(s)<=8192)
    i=0; out=[]
    while i<len(s):
        if s[i:].isspace():break
        m=TOKEN.match(s,i);require(m is not None)
        tok=next(g for g in m.groups() if g is not None)
        out.append(tok if tok.startswith("'") else tok.lower())
        i=m.end()
        require(len(out)<=300)
    return out
class Parser:
    def __init__(self,s):self.t=tokenize(s);self.i=0
    def peek(self):return self.t[self.i] if self.i<len(self.t) else ''
    def pop(self):
        t=self.peek();require(t!='');self.i+=1;return t
    def take(self,t):require(self.pop()==t)
    def match(self,t):
        if self.peek()==t:self.i+=1;return True
        return False
    def end(self):require(self.i==len(self.t))
    def ident(self):
        first=self.pop();require(re.fullmatch(r'[a-z_][a-z_0-9]*',first))
        path=[first]
        while self.match('.'):
            k=self.pop();require(re.fullmatch(r'[a-z_][a-z_0-9]*',k));path.append(k)
            require(len(path)<=3)
        return tuple(path)
    def expr(self,scope):
        x=self.conj(scope)
        while self.match('or'):x=('or',x,self.conj(scope))
        return x
    def conj(self,scope):
        x=self.cmp(scope)
        while self.match('and'):x=('and',x,self.cmp(scope))
        return x
    def cmp(self,scope):
        x=self.jsonop(scope)
        if self.match('='):x=('eq',x,self.jsonop(scope))
        return x
    def jsonop(self,scope):
        x=self.cast(scope)
        while self.match('->>'):x=('json_text',x,self.cast(scope))
        return x
    def cast(self,scope):
        x=self.atom(scope)
        while self.match('::'):
            t=self.ident()
            if t==('pg_catalog','json'):t=('json',)
            if t==('pg_catalog','text'):t=('text',)
            if t==('public','app_role'):t=('app_role',)
            require(t in [('json',),('text',),('app_role',)])
            x=('cast',x,t[0])
        return x
    def atom(self,scope):
        t=self.peek()
        if t=='(':
            self.pop();a=self.expr(scope);self.take(')');return a
        if t=='exists':
            require(scope=='outer');self.pop();self.take('(');self.take('select');self.take('1');self.take('from')
            require(self.ident() in [('user_roles',),('public','user_roles')])
            if self.match('as'):self.take('user_roles')
            elif self.peek()=='user_roles':self.pop()
            self.take('where');x=self.expr('inner');self.take(')')
            return ('exists_user_roles',x)
        if t.startswith("'"):
            self.pop();require(t in ("'request.jwt.claims'","'email'","'admin'"));return ('literal',t[1:-1])
        if t=='true':self.pop();return ('true',)
        ident=self.ident()
        if self.match('('):
            if ident in [('current_setting',),('pg_catalog','current_setting')]:
                require(scope=='outer')
                a=self.expr(scope);self.take(',');b=self.expr(scope);self.take(')')
                return ('current_setting',a,b)
            require(ident==('auth','uid') and scope=='inner');self.take(')');return ('auth_uid',)
        if scope=='outer':
            require(ident in [('email',),('waitlist','email'),('public','waitlist','email')])
            return ('column','waitlist','email')
        require(ident in [('user_id',),('user_roles','user_id'),('public','user_roles','user_id'),('role',),('user_roles','role'),('public','user_roles','role')])
        return ('column','user_roles',ident[-1])
def normalize_known_literals(tree):
    # PostgreSQL inserts explicit coercions around unknown literals; normalize
    # these three EXACT source-typed constants only. All boolean/operator
    # grouping remains represented in the tree.
    if not isinstance(tree,tuple):return tree
    if tree[0]=='cast' and tree[1] in [('literal','request.jwt.claims'),('literal','email')] and tree[2]=='text':return tree[1]
    if tree[0]=='cast' and tree[1]==('literal','admin') and tree[2]=='app_role':return tree[1]
    return tuple(normalize_known_literals(x) for x in tree)
EXPECTED_AST=('or',('eq',('column','waitlist','email'),('json_text',('cast',('current_setting',('literal','request.jwt.claims'),('true',)),'json'),('literal','email'))),('exists_user_roles',('and',('eq',('column','user_roles','user_id'),('auth_uid',)),('eq',('column','user_roles','role'),('literal','admin')))))
def waitlist_exact(expr):
    p=Parser(expr);t=p.expr('outer');p.end();require(normalize_known_literals(t)==EXPECTED_AST)
    return True
PROJECTION=['id','user_id','display_name','avatar_url','bio','location','created_at','updated_at','onboarding_completed']
def view_exact(definition):
    p=Parser(definition);p.take('select')
    for i,n in enumerate(PROJECTION):
        require(p.ident() in [(n,),('profiles',n),('public','profiles',n)])
        if i<len(PROJECTION)-1:p.take(',')
    p.take('from');require(p.ident() in [('profiles',),('public','profiles')])
    if p.match('as'):p.take('profiles')
    elif p.peek()=='profiles':p.pop()
    p.match(';');p.end();return True
# Actual PG17 stock public default table ACL verified before source DDL (for
# postgres grantor); this view's explicit SELECT grants were already in that
# stock default. Do not enlarge or silently tolerate an extra grantee/right.
RIGHTS=['SELECT','INSERT','UPDATE','DELETE','TRUNCATE','REFERENCES','TRIGGER','MAINTAIN']
GRANTEES=['postgres','anon','authenticated','service_role']
def view_acl_exact(rows):
    require(type(rows) is list)
    expected={(g,'postgres',r,False) for g in GRANTEES for r in RIGHTS}
    actual=[]
    for row in rows:
        require(type(row) is dict and set(row)=={'grantee','grantor','privilege','isGrantable'} and type(row['isGrantable']) is bool)
        actual.append((row['grantee'],row['grantor'],row['privilege'],row['isGrantable']))
    require(len(actual)==len(expected) and set(actual)==expected)
    return True
