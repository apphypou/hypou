"""Static protocol: never echo SQL output or backend error messages."""
from hashlib import sha256
from pathlib import Path
import sys

FILES = [('admit.sql','d39eb6121c856517754ddc0e85d5fd13ea69be9bf8c26d3172bcd4b75c23c3e2'),
 ('component.sql','4e20f49d774b26b489f2aaa0746f97e8653dde280412edfa304e5e6d54152d48'),
 ('check.sql','34938ccdf9af6e54b7b951b9181bfbd45030913057e3b9869a326ef4c88b558f')]
OBSERVER = b"""SELECT CASE WHEN EXISTS(SELECT FROM pg_catalog.pg_class c CROSS JOIN LATERAL pg_catalog.aclexplode(coalesce(c.relacl,pg_catalog.acldefault('r',c.relowner))) a WHERE c.oid='public.profiles'::regclass AND a.grantee<>c.relowner) THEN 'T1' ELSE 'T0' END;
SELECT CASE WHEN EXISTS(SELECT FROM pg_catalog.pg_proc p CROSS JOIN LATERAL pg_catalog.aclexplode(coalesce(p.proacl,pg_catalog.acldefault('f',p.proowner))) a WHERE p.oid='public.handle_new_user()'::regprocedure AND a.grantee<>p.proowner) THEN 'F1' ELSE 'F0' END;
"""

def build():
    chunks=[]
    for n,h in FILES:
        p=Path(__file__).parent/n
        if p.is_symlink() or not p.is_file(): raise ValueError
        b=p.read_bytes()
        if sha256(b).hexdigest()!=h or not b.endswith(b'\n'): raise ValueError
        chunks.append(b)
    return b'\\echo P\n'+chunks[0]+b'\\echo D\n'+chunks[1]+b'\\echo O\n'+OBSERVER+b'\\echo C\n'+chunks[2]+b'\\echo A\n'

def category(b):
    if b==b'P\n': return 'PRECONDITION'
    if b==b'P\nD\n': return 'DDL'
    if b in (b'P\nD\nO\n',b'P\nD\nO\nT0\n',b'P\nD\nO\nT1\n'): return 'OBSERVER'
    for t in (0,1):
        for f in (0,1):
            prefix=f'P\nD\nO\nT{t}\nF{f}\nC\n'.encode()
            if b==prefix: return ('TABLE_ACL' if t else 'FUNCTION_ACL' if f else 'POSTCONDITION')
            if b==prefix+b'A\n' and not t and not f: return 'ADMITTED'
    return 'UNCLASSIFIED'

if __name__=='__main__':
    if sys.argv[1:]==['render']:
        sys.stdout.buffer.write(build())
    elif sys.argv[1:]==['classify']:
        b=sys.stdin.buffer.read(129)
        if len(b)>128:
            while sys.stdin.buffer.read(4096): pass
        print(category(b) if len(b)<=128 else 'UNCLASSIFIED')
    else: sys.exit(2)
