"""Bounded source-specific J51 catalog expression comparators.
Accept only known source shapes and narrow PG17 deparse variants.
Never execute, generate, or rewrite SQL.
"""
import hashlib, importlib.util, re
from pathlib import Path
P = Path(__file__).with_name('exact_deparse.py')
if hashlib.sha256(P.read_bytes()).hexdigest() != '9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc':
    raise ValueError('prior helper mismatch')
S = importlib.util.spec_from_file_location('j51_prior_parser', P)
prev = importlib.util.module_from_spec(S); S.loader.exec_module(prev)
require = prev.require

class Archive(prev.Parser):
    def cast(self, scope):
        return self.atom(scope)
    def relation(self, table, alias):
        require(self.ident() in [(table,), ('public', table)])
        self.match('as')
        self.take(alias)
    def atom(self, scope):
        if self.match('('):
            x = self.expr(scope); self.take(')'); return x
        if self.match('exists'):
            require(scope == 'outer')
            self.take('('); self.take('select'); self.take('1'); self.take('from')
            grouped = self.match('(')
            self.relation('conversations', 'c')
            self.match('inner'); self.take('join'); self.relation('matches', 'm')
            self.take('on')
            on = self.expr('join')
            if grouped: self.take(')')
            self.take('where'); where = self.expr('inner'); self.take(')')
            return ('exists_archive_join', on, where)
        ref = self.ident()
        if self.match('('):
            require(ref == ('auth', 'uid') and scope in ('outer', 'inner'))
            self.take(')'); return ('auth_uid',)
        if scope == 'outer':
            require(ref in [('user_id',), ('conversation_archives', 'user_id'), ('public', 'conversation_archives', 'user_id')])
            return ('outer', 'user_id')
        if scope == 'inner' and ref in [('conversation_archives', 'conversation_id'), ('public', 'conversation_archives', 'conversation_id')]:
            return ('outer', 'conversation_id')
        allowed = [('m', 'id'), ('c', 'match_id')] if scope == 'join' else [('c', 'id'), ('m', 'user_a_id'), ('m', 'user_b_id')]
        require(ref in allowed)
        return ref

ARCHIVE_AST = ('and', ('eq', ('outer', 'user_id'), ('auth_uid',)),
    ('exists_archive_join', ('eq', ('m', 'id'), ('c', 'match_id')),
     ('and', ('eq', ('c', 'id'), ('outer', 'conversation_id')),
      ('or', ('eq', ('m', 'user_a_id'), ('auth_uid',)), ('eq', ('m', 'user_b_id'), ('auth_uid',))))))

def archive_exact(raw):
    p = Archive(raw); v = p.expr('outer'); p.end(); require(v == ARCHIVE_AST)
    return True

# Numeric literal/comparison grammar only. No arbitrary arithmetic, casts of
# columns, generic SQL expressions, or normalization of identifiers.
NUMTOK = re.compile(r"\s*(?:(>=|<=|::|[().])|('[0-9]+')|([A-Za-z_][A-Za-z_0-9]*)|([0-9]+))")
class Numeric(prev.Parser):
    def __init__(self, raw, datatype, column=None):
        require(type(raw) is str and len(raw) <= 512)
        self.t = []; self.i = 0; self.datatype = datatype; self.column = column
        i = 0
        while i < len(raw):
            if raw[i:].isspace(): break
            m = NUMTOK.match(raw, i); require(m is not None)
            t = next(g for g in m.groups() if g is not None)
            self.t.append(t if t.startswith("'") else t.lower())
            i = m.end(); require(len(self.t) <= 100)
    def expr(self, _scope=None):
        v = self.cmp()
        while self.match('and'):
            v = ('and', v, self.cmp())
        return v
    def cmp(self):
        left = self.atom()
        op = self.peek()
        if op in ('>=', '<='):
            self.pop()
            return (op, left, self.atom())
        return left
    def atom(self):
        if self.match('('):
            v = self.expr(); self.take(')')
        else:
            token = self.pop()
            if token.isdigit():
                # Pin decimal spellings; no alternate leading zero forms.
                require(token in ('0', '50', '100'))
                v = ('literal', int(token))
            elif token in ("'0'", "'50'", "'100'"):
                v = ('quoted', int(token[1:-1]))
            else:
                require(self.column is not None and token == self.column)
                v = ('column', token)
        if self.match('::'):
            typ = self.ident()
            allowed = [('integer',), ('int4',), ('pg_catalog', 'int4')] if self.datatype == 'integer' else [('numeric',), ('pg_catalog', 'numeric')]
            require(typ in allowed and v[0] in ('literal', 'quoted'))
            v = ('typed_literal', v[1])
        return v

def normalize_numeric(v):
    if isinstance(v, tuple):
        if v[0] == 'typed_literal': return ('literal', v[1])
        return tuple(normalize_numeric(x) for x in v)
    return v

def numeric_literal_exact(raw, value, datatype):
    require(datatype in ('integer', 'numeric') and value in (0, 50, 100))
    p = Numeric(raw, datatype); v = p.expr(); p.end()
    require(normalize_numeric(v) == ('literal', value)); return True

def numeric_constraint_exact(raw, column, datatype, upper=None):
    require((column, datatype, upper) in [('cash_amount_cents','integer',None), ('focal_x','numeric',100), ('focal_y','numeric',100)])
    p = Numeric(raw, datatype, column); v = p.expr(); p.end()
    lower = ('>=', ('column', column), ('literal', 0))
    target = lower if upper is None else ('and', lower, ('<=', ('column', column), ('literal', upper)))
    require(normalize_numeric(v) == target); return True
