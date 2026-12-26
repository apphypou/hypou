"""Digest-bound no-send #115 proof or private psql stream. No SQL files/logs."""
from pathlib import Path
import hashlib,json,os,re,stat,sys
MODEL_SHA='3949f681d22df2707870a55ac1be6e0faecc556cf409b31f29453b3bd3c6c9a6'
PINS={115: {'ordinal': 115, 'path': 'supabase/migrations/20260713160000_expire_ringing_calls.sql', 'bytes': 1950, 'sha256': 'ff18ba1c8a6872801688ad2545a6afa79ac3b425d4e97271bbc398beba01d6cc', 'decision': 'HOLD_ANCHORED_DERIVATIVE', 'candidateBytes': 1526, 'candidateSHA256': 'c967ba76e49f4246f3eb864a4a913a0cac39fc979bf5cfccbe1895e82959f473', 'edits': [{'lineEnd': 3, 'lineStart': 3, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 40, 'sourceSpanSHA256': '83368bc7fcf7d73bdf70a633206ed4efd5bd2fa07856d39dd5b11feacd5831ea'}, {'lineEnd': 75, 'lineStart': 55, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 384, 'sourceSpanSHA256': '11b55cfc5fac31cda18dfa727ed48ff2b179be6fc5ea840e9cfc1a1edfa3cad4'}], 'alternativeFrozenCandidateBytes': 1566, 'alternativeFrozenCandidateSHA256': 'b6835ac12a1f3c23f63ae34d1da9ac383c8359adc5737efc6817b1b0b72f7c99'}}
def digest(b):return hashlib.sha256(b).hexdigest()
def require(value):
    if value is not True:raise ValueError('anchor mismatch')
def plan(ordinal):
    require(ordinal in PINS)
    raw=Path(__file__).with_name('j53-expected-metadata.json').read_bytes()
    require(digest(raw)==MODEL_SHA)
    model=json.loads(raw)
    require(model['executionApproved'] is False and model['finalOrdinal']==117 and model['conditionalDerivativeOrdinals']==[60,90,92,112,115])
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
    # Reproduce the old scheduler-only retained hash without ever materializing it.
    frozen=hashlib.sha256();frozen_size=0
    for number,line in enumerate(lines,1):
        if number not in omit or number==3:
            frozen.update(line);frozen_size+=len(line)
    require(frozen_size==pin['alternativeFrozenCandidateBytes'] and frozen.hexdigest()==pin['alternativeFrozenCandidateSHA256'])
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
    require(len(sys.argv)==3 and sys.argv[1] in ('proof','stream') and sys.argv[2]=='115')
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
