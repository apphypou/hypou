"""Offline J60 source and routine-correspondence adapter; never opens a DB or executes SQL."""
import argparse, hashlib, json, re
from pathlib import Path
BASE = Path(__file__).resolve().parent
PINS = json.loads((BASE/'j60_pins.json').read_text())
HIST = b'https://gfvqympaaglkplzbocbl.supabase.co'
LOCAL = b'https://hypou-stage.test'
DIG = lambda b: hashlib.sha256(b).hexdigest()
COUNTS = [1,2,2,5,2,4,2]
FUNCTION = re.compile(rb'^CREATE OR REPLACE FUNCTION public\.(\w+)\s*\(([^)]*)\)\s+(RETURNS\s+[^$]*?)\bAS\s*\$\$(.*?)\$\$\s*;',re.M|re.S|re.I)
TYPES = {b'uuid',b'text',b'uuid[]',b'text[]',b'integer',b'public.app_role'}
def need(v):
    if not v: raise ValueError('source or shape mismatch')
def source(tree,ordinal):
    need(type(ordinal) is int and 138<=ordinal<=144); spec=PINS[ordinal-138]
    need(spec['ordinal']==ordinal)
    root=Path(tree).resolve(strict=True); f=root/spec['path']
    need(f.resolve(strict=True)==f and f.is_file())
    b=f.read_bytes(); need(len(b)==spec['bytes'] and DIG(b)==spec['sha256'])
    need(hashlib.sha1(b'blob '+str(len(b)).encode()+b'\0'+b).hexdigest()==spec['gitBlob'])
    lines=b.splitlines(True); marks=spec['hostLines']
    need([n for n,s in enumerate(lines,1) if HIST in s]==marks)
    for n in marks:
        s=lines[n-1];need(s.count(HIST)==1 and HIST+b'/storage/v1/object/public/' in s)
        lines[n-1]=s.replace(HIST,LOCAL)
    data=b''.join(lines);need(DIG(data)==spec['localSHA256'] and HIST not in data)
    return data
def expected_routines(tree,i):
    sql=source(tree,i); identities=[]
    for name,params,header,body in FUNCTION.findall(sql):
        types=[]
        for arg in (params.split(b',') if params.strip() else []):
            words=arg.lower().split();need(len(words)>=2 and words[1] in TYPES)
            types.append(words[1])
        sig=(b'public.'+name+b'('+b','.join(types)+b')').decode()
        header=header.lower()
        lang=re.search(rb'\blanguage\s+(sql|plpgsql)\b',header);need(lang)
        path=re.search(rb'\bset search_path\s*=\s*([^\n]+)',header);need(path)
        string=path[1].strip().decode();need(re.fullmatch('public(, (storage|extensions))?',string))
        identities.append((sig,DIG(body),lang[1].decode(),b'security definer' in header,b'strict' in header,
                           'i' if b'immutable' in header else 's' if b'stable' in header else 'v',string))
    need(len(identities)==COUNTS[i-138] and len(set(row[0] for row in identities))==len(identities))
    return identities
def routine_check_sql(tree,i):
    """A read-only phase check. Equates exact stored bodies + flags; never invokes routines."""
    rows=[]
    for sig,h,l,sec,strict,vol,path in expected_routines(tree,i):
        rows.append(f"('{sig}','{h}','{l}',{str(sec).lower()},{str(strict).lower()},'{vol}','search_path={path}')")
    return """WITH expected(sig,sha,lang,definer,strict,vol,path) AS (VALUES """+',\n'.join(rows)+""")
SELECT NOT EXISTS (SELECT 1 FROM expected e
 LEFT JOIN pg_catalog.pg_proc p ON p.oid=pg_catalog.to_regprocedure(e.sig)
 LEFT JOIN pg_catalog.pg_language l ON l.oid=p.prolang
 WHERE p.oid IS NULL OR pg_catalog.encode(pg_catalog.sha256(pg_catalog.convert_to(p.prosrc,'UTF8')),'hex') IS DISTINCT FROM e.sha
 OR l.lanname::text IS DISTINCT FROM e.lang OR p.prosecdef IS DISTINCT FROM e.definer
 OR p.proisstrict IS DISTINCT FROM e.strict OR p.provolatile::text IS DISTINCT FROM e.vol
 OR p.proconfig IS DISTINCT FROM ARRAY[e.path]);\n"""
if __name__=='__main__':
    a=argparse.ArgumentParser();a.add_argument('tree');a.add_argument('--check-sql',type=int,choices=range(138,145));args=a.parse_args()
    if args.check_sql: print(routine_check_sql(args.tree,args.check_sql),end='')
    else:print(json.dumps([{'ordinal':i,'bytes':len(source(args.tree,i)),'sha256':DIG(source(args.tree,i)),'routines':[x[0] for x in expected_routines(args.tree,i)]} for i in range(138,145)],indent=2))
