"""Digest-bound no-send #112 proof or private psql stream. No SQL files/logs."""
from pathlib import Path
import hashlib,json,os,re,stat,sys
MODEL_SHA='57325e2b2b295e368caffb4bbd1d3132e08dc5b04f776bfaf245c052d979a5a3'
PINS={112: {'ordinal': 112, 'path': 'supabase/migrations/20260701184500_restore_notify_push_auth.sql', 'bytes': 1073, 'sha256': 'db0c4c5dbfd5544fba1953f412449a162522073541475788c51f8cc5175ed342', 'decision': 'HOLD_ANCHORED_DERIVATIVE', 'candidateBytes': 390, 'candidateSHA256': 'dfacb378605564f9277d1475c7e91c27c39424a1ddf43b0c023d804407beae3e', 'edits': [{'lineEnd': 15, 'lineStart': 13, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 34, 'sourceSpanSHA256': 'c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb'}, {'lineEnd': 20, 'lineStart': 17, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 248, 'sourceSpanSHA256': 'fead51524bc3c9e71ba86682e8c0755741e8ad2150d728040cc44142d7ca6453'}, {'lineEnd': 40, 'lineStart': 22, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 401, 'sourceSpanSHA256': '73a0a7e3825e3c939692d8cf29162ad3b6544f7aa0cf597fff32fc57463cfdd8'}], 'inertBodySHA256': '77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87'}}
def digest(b):return hashlib.sha256(b).hexdigest()
def require(value):
    if value is not True:raise ValueError('anchor mismatch')
def plan(ordinal):
    require(ordinal in PINS)
    raw=Path(__file__).with_name('j52-expected-metadata.json').read_bytes()
    require(digest(raw)==MODEL_SHA)
    model=json.loads(raw)
    require(model['executionApproved'] is False and model['finalOrdinal']==114 and model['conditionalDerivativeOrdinals']==[60,90,92,112])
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
                require(not bool(re.search(rb'(?i)\b(?:pg_net|net\.|vault\.|cron\.|http_(?:post|get))|https?://|\bcreate\s+extension',line)))
            remaining.update(line);size+=len(line)
    require(size==pin['candidateBytes'] and remaining.hexdigest()==pin['candidateSHA256'])
    require(len(raw)-size==sum(e['sourceSpanBytes'] for e in pin['edits']))
    return lines,omit
def main():
    require(len(sys.argv)==3 and sys.argv[1] in ('proof','stream') and sys.argv[2]=='112')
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
