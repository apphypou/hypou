"""Digest-bound no-send #128 proof or private psql stream. No SQL files/logs."""
from pathlib import Path
import hashlib,json,os,re,stat,sys
MODEL_SHA='ddcfc05db0a8ea9018ff78215f5ccff6439d71f01edacc87d87ab4ce2083c4d0'
PINS={128: {'ordinal': 128, 'path': 'supabase/migrations/20260820133000_independent_database_monitoring.sql', 'bytes': 907, 'sha256': '2516f62a59366e7a22828a9ca1788c23fd941fec2302fc9b17f47a00ee070334', 'decision': 'HOLD_ANCHORED_DERIVATIVE', 'candidateBytes': 491, 'candidateSHA256': '734cabb65aab2b23b74492b2337638384d78fe8b653dad61d7eb446bf07fee40', 'edits': [{'lineEnd': 27, 'lineStart': 18, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 416, 'sourceSpanSHA256': 'f9bb973cca83deec4856757e42e5e3fe6130f1f080d9aace92463fa3838a95df'}]}}
def digest(b):return hashlib.sha256(b).hexdigest()
def require(value):
    if value is not True:raise ValueError('anchor mismatch')
def plan(ordinal):
    require(ordinal in PINS)
    raw=Path(__file__).with_name('j57-expected-metadata.json').read_bytes()
    require(digest(raw)==MODEL_SHA)
    model=json.loads(raw)
    require(model['executionApproved'] is False and model['finalOrdinal']==130 and model['conditionalDerivativeOrdinals']==[60,90,92,112,115,128])
    r=model['receipts'][ordinal-1];pin=PINS[ordinal]
    require({k:r[k] for k in pin}==pin)
    return pin
def verify(raw,pin):
    require(len(raw)==pin['bytes'] and digest(raw)==pin['sha256'])
    lines=raw.splitlines(keepends=True)
    require(sum(map(len,lines))==len(raw) and digest(b''.join(lines))==pin['sha256'])
    omit=set()
    for edit in pin['edits']:
        start,end=edit['lineStart'],edit['lineEnd']
        require(1<=start<=end<=len(lines) and not omit.intersection(range(start,end+1)) and edit['operation']=='OMIT_ANCHORED_SPAN')
        span=hashlib.sha256();size=0
        for line in lines[start-1:end]:
            span.update(line);size+=len(line)
        require(size==edit['sourceSpanBytes'] and span.hexdigest()==edit['sourceSpanSHA256'])
        omit.update(range(start,end+1))
    remaining=hashlib.sha256();size=0
    for number,line in enumerate(lines,1):
        if number not in omit:
            if not line.lstrip().startswith(b'--'):
                require(not bool(re.search(rb'(?i)\b(?:pg_net|pg_cron|net\.|vault\.|cron\.|http_(?:post|get))|https?://|\bcreate\s+extension',line)))
            remaining.update(line);size+=len(line)
    require(size==pin['candidateBytes'] and remaining.hexdigest()==pin['candidateSHA256'])
    require(len(raw)-size==sum(e['sourceSpanBytes'] for e in pin['edits']))
    return lines,omit
def main():
    require(len(sys.argv)==3 and sys.argv[1] in ('proof','stream') and sys.argv[2]=='128')
    pin=plan(int(sys.argv[2]))
    fd=os.open(pin['path'],os.O_RDONLY|os.O_NOFOLLOW)
    with os.fdopen(fd,'rb') as source:
        require(stat.S_ISREG(os.fstat(source.fileno()).st_mode))
        raw=source.read(pin['bytes']+1)
    lines,omit=verify(raw,pin)
    # proof mode emits fixed hash-only receipt, no candidate bytes assembled.
    if sys.argv[1]=='proof':
        print(json.dumps({'ordinal':pin['ordinal'],'sourceSHA256':pin['sha256'],'candidateSHA256':pin['candidateSHA256'],'candidateBytes':pin['candidateBytes'],'verified':True},sort_keys=True))
        return
    candidate=b''.join(line for number,line in enumerate(lines,1) if number not in omit)
    require(len(candidate)==pin['candidateBytes'] and digest(candidate)==pin['candidateSHA256'])
    # No source/derivative data released until all exact checks pass.
    require(sys.stdout.buffer.write(candidate)==len(candidate))
    sys.stdout.buffer.flush()
if __name__=='__main__':
    try:main()
    except Exception:raise SystemExit(1)
