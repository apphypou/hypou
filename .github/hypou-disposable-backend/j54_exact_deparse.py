"""Source-specific J54 catalog readers; no SQL composition or execution."""
import hashlib,importlib.util
from pathlib import Path
P=Path(__file__).resolve().parent
def load(name,sha):
    p=P/name;assert hashlib.sha256(p.read_bytes()).hexdigest()==sha
    s=importlib.util.spec_from_file_location('j54_'+name[:-3],p)
    m=importlib.util.module_from_spec(s);s.loader.exec_module(m);return m
prev51=load('j51_exact_deparse.py','952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7')
prev53=load('j53_exact_deparse.py','8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b')
require=prev51.require
class CallBlocked(prev53.Blocked):
    def atom(self,scope):
        if self.match('('):
            x=self.expr(scope);self.take(')');return x
        ref=self.ident()
        if self.match('('):
            if ref==('auth','uid'):
                self.take(')');return ('auth_uid',)
            name=ref[-1]
            require(ref in [(name,),('public',name)] and name in ('is_conversation_participant','is_conversation_blocked'))
            arg=self.atom(scope);self.take(')');require(arg==('column','conversation_id'))
            return (name,arg)
        require(ref in [('caller_id',),('call_sessions','caller_id'),('public','call_sessions','caller_id'),('conversation_id',),('call_sessions','conversation_id'),('public','call_sessions','conversation_id')])
        return ('column',ref[-1])
CALL_AST=('and',('and',('eq',('auth_uid',),('column','caller_id')),('is_conversation_participant',('column','conversation_id'))),('not',('is_conversation_blocked',('column','conversation_id'))))
def caller_exact(raw):
    p=CallBlocked(raw);v=p.expr('outer');p.end();require(v==CALL_AST);return True
class Scale(prev51.Numeric):
    def atom(self):
        if self.match('('):
            v=self.expr();self.take(')')
        else:
            token=self.pop()
            if token in ('1','4'):
                v=('literal',int(token))
            elif token in ("'1'","'4'"):
                v=('quoted',int(token[1:-1]))
            else:
                require(self.column=='focal_scale' and token==self.column);v=('column',token)
        if self.match('::'):
            typ=self.ident();require(typ in [('numeric',),('pg_catalog','numeric')] and v[0] in ('literal','quoted'));v=('typed_literal',v[1])
        return v
def scale_default_exact(raw):
    p=Scale(raw,'numeric');v=p.expr();p.end();require(prev51.normalize_numeric(v)==('literal',1));return True
def scale_constraint_exact(raw):
    p=Scale(raw,'numeric','focal_scale');v=p.expr();p.end()
    target=('and',('>=',('column','focal_scale'),('literal',1)),('<=',('column','focal_scale'),('literal',4)))
    require(prev51.normalize_numeric(v)==target);return True
