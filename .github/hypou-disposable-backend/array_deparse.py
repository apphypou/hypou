"""Narrow PostgreSQL 17 text IN/ANY ARRAY deparse verifier. No SQL execution."""
import re
class Mismatch(ValueError):pass
def require(ok):
    if not ok:raise Mismatch('array predicate mismatch')
TOKEN=re.compile(r"\s*(?:(::|=|[(),.\[\]])|('(?:[^']|'')*')|([A-Za-z_][A-Za-z_0-9]*))")
def tokens(value):
    require(type(value) is str and len(value)<=4096)
    at=0;out=[]
    while at<len(value):
        if value[at:].isspace():break
        m=TOKEN.match(value,at);require(m is not None)
        s=next(x for x in m.groups() if x is not None);out.append(s if s.startswith("'") else s.lower());at=m.end()
        require(len(out)<=128)
    return out
class Parser:
 def __init__(self,t):self.t=t;self.i=0
 def peek(self):return self.t[self.i] if self.i<len(self.t) else ''
 def pop(self):
  s=self.peek();require(bool(s));self.i+=1;return s
 def take(self,x):require(self.pop()==x)
 def match(self,x):
  if self.peek()==x:self.i+=1;return True
  return False
 def label(self):
  x=self.pop();require(x.startswith("'") and x.endswith("'"))
  if self.match('::'):
   if self.match('pg_catalog'):self.take('.')
   self.take('text')
  return x[1:-1]
 def array(self):
  wrapped=self.match('(')
  self.take('array');self.take('[')
  labels=[self.label()]
  while self.match(','):labels.append(self.label())
  self.take(']')
  if wrapped:self.take(')')
  if self.match('::'):
   if self.match('pg_catalog'):self.take('.')
   self.take('text');self.take('[');self.take(']')
  return labels
 def expr(self,col):
  if self.match('('):
   result=self.expr(col);self.take(')');return result
  self.take(col);self.take('=');self.take('any');self.take('(')
  labels=self.array();self.take(')');return labels
def exact(expr,column,labels):
 require(column in ('side','kind','status','platform') and type(labels) is list and len(labels)>=2 and all(type(x) is str for x in labels))
 p=Parser(tokens(expr));actual=p.expr(column);require(p.i==len(p.t) and actual==labels)
 return True
