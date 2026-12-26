"""Narrow source-shaped checks and predicates for J55 metadata. Never executes SQL."""
import hashlib,importlib.util,re
from pathlib import Path
P=Path(__file__).resolve().parent
def load(name,sha):
    p=P/name
    if hashlib.sha256(p.read_bytes()).hexdigest()!=sha:raise ValueError('helper mismatch')
    s=importlib.util.spec_from_file_location('j55_'+name[:-3],p)
    m=importlib.util.module_from_spec(s);s.loader.exec_module(m);return m
base=load('exact_deparse.py','9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc')
array=load('array_deparse.py','bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47')
require=base.require
TOKEN=re.compile(r"\s*(?:(>=|<=|::|=|[(),.])|('[^'\n\r]*')|([A-Za-z_][A-Za-z_0-9]*)|([0-9]+))")
class Exact(base.Parser):
    def __init__(self,raw,columns):
        require(type(raw) is str and len(raw)<=4096)
        self.t=[];self.i=0;self.columns=set(columns);i=0
        while i<len(raw):
            if raw[i:].isspace():break
            m=TOKEN.match(raw,i);require(m is not None)
            v=next(g for g in m.groups() if g is not None);self.t.append(v if v.startswith("'") else v.lower())
            i=m.end();require(len(self.t)<=200)
    def cast(self,scope):return self.atom(scope)
    def cmp(self,scope):
        left=self.atom(scope)
        if self.match('between'):
            lo=self.atom(scope);self.take('and');hi=self.atom(scope)
            return ('and',('>=',left,lo),('<=',left,hi))
        if self.match('is'):
            neg=self.match('not');self.take('null');return ('nonnull' if neg else 'null',left)
        op=self.peek()
        if op in ('=','>=','<='):self.pop();return (op,left,self.atom(scope))
        return left
    def atom(self,scope):
        if self.match('('):
            v=self.expr(scope);self.take(')')
        elif self.peek().isdigit():
            token=self.pop();require(token==str(int(token)) and len(token)<=5);v=('integer',int(token))
        elif self.peek().startswith("'"):
            token=self.pop();require(token in ("'object'","'admin'","'client'","'0'","'10'","'1'","'3'","'8'","'80'","'100'","'120'","'254'","'599'","'4096'"));v=('quoted',token[1:-1])
        else:
            ref=self.ident()
            if self.match('('):
                if ref==('auth','uid'):
                    self.take(')');v=('uid',)
                else:
                    name=ref[-1]
                    if name=='has_role':
                        require(ref in [('has_role',),('public','has_role')])
                        arg=self.atom(scope);self.take(',');role=self.atom(scope);self.take(')');v=('has_role',arg,role)
                    else:
                        require(name in ('char_length','octet_length','jsonb_typeof','lower') and ref in [(name,),('pg_catalog',name)])
                        arg=self.atom(scope);self.take(')');v=(name,arg)
            else:
                require(len(ref)==1 and ref[0] in self.columns);v=('column',ref[0])
        if self.match('::'):
            typ=self.ident()
            if typ in [('text',),('pg_catalog','text')]:
                if v==('column','metadata'):v=('cast_text',v)
                else:
                    require(v[0]=='quoted' and v[1] in ('object','client'));v=('text',v[1])
            elif typ in [('app_role',),('public','app_role')]:
                require(v==('quoted','admin'));v=('role','admin')
            elif typ in [('integer',),('int4',),('pg_catalog','int4'),('smallint',),('int2',),('pg_catalog','int2')]:
                require(v[0] in ('quoted','integer') and str(v[1]).isdigit())
                v=('typed_integer',int(v[1]),'smallint' if typ[-1] in ('smallint','int2') else 'integer')
            else:raise ValueError('unexpected cast')
        return v
def parse(raw,columns):
    p=Exact(raw,columns);v=p.expr('outer');p.end();return v
def canonical(ast,kind=None):
    if isinstance(ast,tuple):
        if ast[0]=='typed_integer':
            require(ast[2]=='integer' or kind=='smallint');return ('integer',ast[1])
        return tuple(canonical(x,kind) for x in ast)
    return ast
C=lambda n:('column',n)
I=lambda n:('integer',n)
def ranged(left,lo,hi):return ('and',('>=',left,I(lo)),('<=',left,I(hi)))
def check_exact(raw,e):
    k=e['kind'];column=e.get('column');typ=e.get('type');lo=e.get('lower');hi=e.get('upper')
    if k=='EXACT_CHAR_LENGTH_RANGE':
        require((column,lo,hi) in [('first_name',1,80),('last_name',1,120),('email',3,254),('trace_id',8,120),('event',3,120),('action',3,120)])
        want=ranged(('char_length',C(column)),lo,hi);cols=[column]
    elif k=='EXACT_NULLABLE_NONNEGATIVE':
        require((column,lo,typ)==('duration_ms',0,'integer'));want=('or',('null',C(column)),('>=',C(column),I(0)));cols=[column]
    elif k=='EXACT_NULLABLE_NUMERIC_RANGE':
        require((column,lo,hi,typ)==('http_status',100,599,'integer'));want=('or',('null',C(column)),ranged(C(column),lo,hi));cols=[column]
    elif k=='EXACT_JSONB_OBJECT':
        require(column=='metadata');want=('=',('jsonb_typeof',C(column)),('text','object'));cols=[column]
    elif k=='EXACT_JSONB_TEXT_OCTET_LIMIT':
        require(column=='metadata' and hi==4096);want=('<=',('octet_length',('cast_text',C(column))),I(hi));cols=[column]
    elif k=='EXACT_EITHER_NOT_NULL':
        require(e['columns']==['user_id','anonymous_id']);cols=e['columns'];want=('or',('nonnull',C('user_id')),('nonnull',C('anonymous_id')))
    elif k=='EXACT_COLUMN_GTE':
        require((e['left'],e['right'],typ)==('period_end','period_start','date'));cols=['period_end','period_start'];want=('>=',C('period_end'),C('period_start'))
    elif k=='EXACT_NONNEGATIVE':
        require((column,lo,typ)==('amount_cents',0,'integer'));cols=[column];want=('>=',C(column),I(0))
    elif k=='EXACT_NUMERIC_RANGE':
        require((column,lo,hi,typ)==('score',0,10,'smallint'));cols=[column];want=ranged(C(column),lo,hi)
    else:raise ValueError('unexpected source check')
    require(canonical(parse(raw,cols),typ)==want);return True
def text_array_exact(raw,column,labels):
    require((column,labels) in [('source',['client','edge']),('level',['info','warn','error']),('level',['warn','error']),('event_name',['landing_viewed','signup_completed','item_created','search_performed','trade_started','trade_completed','app_opened','feedback_submitted'])])
    p=array.Parser(array.tokens(raw));actual=p.expr(column);require(p.i==len(p.t) and actual==labels);return True
def lower_email_exact(raw):
    require(parse(raw,['email'])==('lower',C('email')));return True
def not_null_exact(raw,column):
    require(column=='user_id' and parse(raw,[column])==('nonnull',C(column)));return True
def policy_exact(raw,e):
    k=e['kind']
    if k=='EXACT_ADMIN_ROLE':
        require(e==dict(kind=k,role='admin',function='has_role',uid='auth.uid'));cols=[];want=('has_role',('uid',),('role','admin'))
    elif k=='EXACT_UID_OWNER':
        require(e==dict(kind=k,column='user_id',uidFirst=True));cols=['user_id'];want=('=',('uid',),C('user_id'))
    elif k=='EXACT_CLIENT_DIAGNOSTIC_OWNER':
        require(e==dict(kind=k,sourceColumn='source',sourceLabel='client',ownerColumn='user_id'));cols=['source','user_id'];want=('and',('=',C('source'),('text','client')),('=',C('user_id'),('uid',)))
    else:raise ValueError('unknown policy')
    require(parse(raw,cols)==want);return True
