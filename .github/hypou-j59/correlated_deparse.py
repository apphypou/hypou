"""Exact bounded #66 predicate deparse checker; no SQL emission or database."""
import hashlib,importlib.util,pathlib,sys
from pathlib import Path
P=Path(__file__).with_name('exact_deparse.py')
assert hashlib.sha256(P.read_bytes()).hexdigest()=='9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc'
spec=importlib.util.spec_from_file_location('exact_prev',P);prev=importlib.util.module_from_spec(spec);spec.loader.exec_module(prev)
require=prev.require
class Correlated(prev.Parser):
    # No casts or coerced literal shortcuts in this UUID-only source predicate.
    def cast(self,scope):return self.atom(scope)
    def atom(self,scope):
        if self.peek()=='(':
            self.pop();x=self.expr(scope);self.take(')');return x
        if self.peek()=='exists':
            require(scope=='outer')
            self.pop();self.take('(');self.take('select');self.take('1');self.take('from')
            require(self.ident() in [('matches',),('public','matches')])
            if self.match('as'):self.take('matches')
            elif self.peek()=='matches':self.pop()
            self.take('where');x=self.expr('inner');self.take(')')
            return ('exists_matches',x)
        require(scope=='inner')
        ref=self.ident()
        if self.match('('):
            require(ref==('auth','uid'));self.take(')');return ('auth_uid',)
        if ref in [('items','id'),('public','items','id')]:
            return ('outer','items','id')
        c=ref[-1]
        require(c in ('item_a_id','item_b_id','user_a_id','user_b_id') and ref in [(c,),('matches',c),('public','matches',c)])
        return ('inner','matches',c)
EXPECTED=('exists_matches',('and',('or',('eq',('inner','matches','item_a_id'),('outer','items','id')),('eq',('inner','matches','item_b_id'),('outer','items','id'))),('or',('eq',('inner','matches','user_a_id'),('auth_uid',)),('eq',('inner','matches','user_b_id'),('auth_uid',)))))
def exact(expr):
    p=Correlated(expr);value=p.expr('outer');p.end();require(value==EXPECTED)
    return True
