"""Strict source-specific catalog predicate readers; no SQL emitter or executor."""
import hashlib,importlib.util,re
from pathlib import Path
P=Path(__file__).with_name('exact_deparse.py')
if hashlib.sha256(P.read_bytes()).hexdigest()!='9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc':raise ValueError('prior helper mismatch')
S=importlib.util.spec_from_file_location('j53_prior',P)
prev=importlib.util.module_from_spec(S);S.loader.exec_module(prev)
require=prev.require
TOK=re.compile(r"\s*(?:(=|[(),.\[\]])|([A-Za-z_][A-Za-z_0-9]*)|([0-9]+))")
class Hype(prev.Parser):
    def __init__(self,raw):
        require(type(raw) is str and len(raw)<=8192)
        self.t=[];self.i=0;i=0
        while i<len(raw):
            if raw[i:].isspace():break
            m=TOK.match(raw,i);require(m is not None)
            self.t.append(next(g for g in m.groups() if g is not None).lower());i=m.end()
            require(len(self.t)<=300)
    def relation(self,table,alias):
        require(self.ident() in [(table,),('public',table)])
        self.match('as');self.take(alias)
    def cast(self,scope):return self.atom(scope)
    def cmp(self,scope):
        x=self.atom(scope)
        if self.match('in'):
            require(scope=='inner' and x==('auth_uid',));self.take('(')
            a=self.atom(scope);self.take(',');b=self.atom(scope);self.take(')')
            return ('membership',x,a,b)
        if self.match('='):
            if self.match('any'):
                require(scope=='inner' and x==('auth_uid',));self.take('(')
                grouped=self.match('(')
                self.take('array');self.take('[')
                a=self.atom(scope);self.take(',');b=self.atom(scope);self.take(']')
                if grouped:self.take(')')
                self.take(')')
                return ('membership',x,a,b)
            return ('eq',x,self.atom(scope))
        return x
    def atom(self,scope):
        if self.match('('):
            x=self.expr(scope);self.take(')');return x
        if self.match('exists'):
            require(scope=='outer')
            self.take('(');self.take('select');self.take('1');self.take('from')
            grouped=self.match('(')
            self.relation('conversations','c');self.match('inner');self.take('join');self.relation('matches','m')
            self.take('on');on=self.expr('join')
            if grouped:self.take(')')
            self.take('where');where=self.expr('inner');self.take(')')
            return ('exists_hype_join',on,where)
        ref=self.ident()
        if self.match('('):
            require(ref==('auth','uid') and scope in ('outer','inner'));self.take(')');return ('auth_uid',)
        if scope=='outer':
            require(ref in [('user_id',),('conversation_hype_states','user_id'),('public','conversation_hype_states','user_id')])
            return ('outer','user_id')
        if scope=='inner' and ref in [('conversation_hype_states','conversation_id'),('public','conversation_hype_states','conversation_id')]:return ('outer','conversation_id')
        allowed=[('m','id'),('c','match_id')] if scope=='join' else [('c','id'),('m','user_a_id'),('m','user_b_id')]
        require(ref in allowed);return ref
HYPE_AST=('and',('eq',('outer','user_id'),('auth_uid',)),('exists_hype_join',('eq',('m','id'),('c','match_id')),('and',('eq',('c','id'),('outer','conversation_id')),('membership',('auth_uid',),('m','user_a_id'),('m','user_b_id')))))
# PostgreSQL 17.12 transformAExprIn treats both source right-hand row
# Vars as ordered equality OR branches. Accept ONLY the complete alternate
# source AST, never flatten/reorder/normalize arbitrary OR or other nodes.
HYPE_VAR_OR_AST=('and',('eq',('outer','user_id'),('auth_uid',)),('exists_hype_join',('eq',('m','id'),('c','match_id')),('and',('eq',('c','id'),('outer','conversation_id')),('or',('eq',('auth_uid',),('m','user_a_id')),('eq',('auth_uid',),('m','user_b_id'))))))
def hype_exact(raw):
    p=Hype(raw);v=p.expr('outer');p.end();require(v in (HYPE_AST,HYPE_VAR_OR_AST));return True
class Blocked(prev.Parser):
    def cast(self,scope):return self.atom(scope)
    def cmp(self,scope):
        if self.match('not'):return ('not',self.cmp(scope))
        x=self.atom(scope)
        if self.match('='):return ('eq',x,self.atom(scope))
        return x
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
        require(ref in [('sender_id',),('messages','sender_id'),('public','messages','sender_id'),('conversation_id',),('messages','conversation_id'),('public','messages','conversation_id')])
        return ('column',ref[-1])
BLOCKED_AST=('and',('and',('is_conversation_participant',('column','conversation_id')),('eq',('auth_uid',),('column','sender_id'))),('not',('is_conversation_blocked',('column','conversation_id'))))
def blocked_exact(raw):
    p=Blocked(raw);v=p.expr('outer');p.end();require(v==BLOCKED_AST);return True
