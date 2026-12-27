"""J56 exact source-shaped catalog predicates; no SQL construction or runtime."""
from pathlib import Path
import hashlib,importlib.util
P=Path(__file__).resolve().parent
p=P/'j55_exact_deparse.py'
if hashlib.sha256(p.read_bytes()).hexdigest()!='67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a':raise ValueError('prior helper mismatch')
spec=importlib.util.spec_from_file_location('j56_prior',p);prev=importlib.util.module_from_spec(spec);spec.loader.exec_module(prev)
require=prev.require
LABELS=['landing_viewed','signup_completed','onboarding_completed','app_opened','session_started','search_performed','item_created','item_viewed','swipe_created','favorite_created','trade_started','trade_accepted','trade_completed','message_sent','subscription_started','nps_answered','feedback_submitted']
class Trimmed(prev.Exact):
    def atom(self,scope):
        # PostgreSQL parser rewrites one-argument SQL TRIM to btrim.
        # No optional character list, schema variation or other trim modes.
        if self.peek() in ('trim','btrim') or self.t[self.i:self.i+3]==['pg_catalog','.','btrim']:
            ref=self.ident();require(ref in [('trim',),('btrim',),('pg_catalog','btrim')])
            self.take('(')
            if ref==('trim',) and self.match('both'):self.take('from')
            arg=self.atom(scope);self.take(')');require(arg==prev.C('reason'));return ('trimmed',arg)
        return super().atom(scope)
class Staff(prev.Exact):
    def atom(self,scope):
        if self.peek()=='is_staff' or self.t[self.i:self.i+3]==['public','.','is_staff']:
            ref=self.ident();require(ref in [('is_staff',),('public','is_staff')]);self.take('(');uid=self.atom(scope);self.take(')');require(uid==('uid',));return ('staff',uid)
        return super().atom(scope)
def staff_exact(raw):
    p=Staff(raw,[]);value=p.expr('outer');p.end();require(value==('staff',('uid',)));return True
def trimmed_reason_exact(raw):
    p=Trimmed(raw,['reason']);v=p.expr('outer');p.end()
    require(prev.canonical(v)==prev.ranged(('char_length',('trimmed',prev.C('reason'))),3,500));return True
def nullness_equal_exact(raw):
    require(prev.parse(raw,['lifted_at','lifted_by'])==('=',('null',prev.C('lifted_at')),('null',prev.C('lifted_by'))));return True
def lifted_null_exact(raw):
    require(prev.parse(raw,['lifted_at'])==('null',prev.C('lifted_at')));return True
def event_labels_exact(raw,labels):
    require(labels==LABELS)
    p=prev.array.Parser(prev.array.tokens(raw));actual=p.expr('event_name');require(p.i==len(p.t) and actual==LABELS);return True
