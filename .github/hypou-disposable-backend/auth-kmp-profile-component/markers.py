"""Emit only bounded classifications; SQL/client diagnostics never leave the private pipe."""
from hashlib import sha256
from pathlib import Path
import sys
FILES = {'admit.sql': 'd39eb6121c856517754ddc0e85d5fd13ea69be9bf8c26d3172bcd4b75c23c3e2', 'component.sql': '4e20f49d774b26b489f2aaa0746f97e8653dde280412edfa304e5e6d54152d48', 'stock.sql': '912328124edbaa5916f9f60196fb00e0caa19699751a35543a0cf47b87e35457', 'roles.sql': 'b38e6e3b39aa426f2637726c0ac068ece00140f62a1fd2c9fe16b6b15771fb91', 'check.sql': '854f25829c416d6308705fa2706d91671a676877f06c9e2b5ad5c60a8a50aa3d'}

def read(name):
    p=Path(__file__).parent/name
    if p.is_symlink() or not p.is_file(): raise ValueError
    b=p.read_bytes()
    if sha256(b).hexdigest()!=FILES[name] or not b.endswith(b'\n'): raise ValueError
    return b

def guard(expr):
    return b"DO $guard$ BEGIN IF ("+expr+b") IS NOT TRUE THEN RAISE EXCEPTION 'fixture guard'; END IF; END $guard$;\n"

def parts():
    stock=read('stock.sql'); roles=read('roles.sql')
    split=b"SELECT current_user='supabase_admin'"; assert stock.count(split)==1
    prefix=stock.split(split)[0]
    for code,pred in [(b'B',b"source='schema-default'"),(b'T',b"source='object' AND kind='r'"),(b'F',b"source='object' AND kind='f'")]:
        exp=b'SELECT * FROM expected WHERE '+pred
        actual=b'SELECT * FROM actual WHERE '+pred
        yield code,prefix+b'SELECT NOT EXISTS (('+exp+b' EXCEPT ALL '+actual+b') UNION ALL ('+actual+b' EXCEPT ALL '+exp+b')))\n'
    # Full pinned assertion is not replaced by diagnostic subsets.
    yield b'S',stock
    yield b'R',roles

def build():
    return (b'\\echo P\n'+read('admit.sql')+b'\\echo D\n'+read('component.sql')
            +b''.join(b'\\echo '+code+b'\n'+guard(expr) for code,expr in parts())
            +b'\\echo C\n'+read('check.sql')+b'\\echo A\n')

def category(b):
    codes=b'P D B T F S R C A'.split()
    result=['PRECONDITION','DDL','DEFAULT_ACL','TABLE_ACL','FUNCTION_ACL','STOCK_ACL','ROLE_GATE','POSTCONDITION','ADMITTED']
    for i,name in enumerate(result):
        if b==b'\n'.join(codes[:i+1])+b'\n': return name
    return 'UNCLASSIFIED'

if __name__=='__main__':
    if sys.argv[1:]==['render']:
        sys.stdout.buffer.write(build())
    elif sys.argv[1:]==['readback']:
        sys.stdout.buffer.write(b'SELECT ('+read('stock.sql')+b' AND '+read('roles.sql')+b') IS TRUE;\n')
    elif sys.argv[1:]==['classify']:
        b=sys.stdin.buffer.read(129)
        if len(b)>128:
            while sys.stdin.buffer.read(4096): pass
        print(category(b) if len(b)<=128 else 'UNCLASSIFIED')
    else: sys.exit(2)
