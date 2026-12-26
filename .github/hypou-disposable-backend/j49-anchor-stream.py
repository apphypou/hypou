"""Digest-bound no-send #90/#92 proof or private psql stream. No SQL files/logs."""
from pathlib import Path
import hashlib,json,os,re,stat,sys
MODEL_SHA='d39172e041a6a97a4c0ba383b20d2dca9c0bdfcab6d7e935d2b8aa826864c72b'
PINS={90: {'ordinal': 90, 'path': 'supabase/migrations/20260518021424_.sql', 'bytes': 7121, 'sha256': '41b31f4e0d3e744ac36cec10a1d58568e8ad20a1ca0d4d40386e0cf9abe3a39c', 'decision': 'HOLD_ANCHORED_DERIVATIVE', 'candidateBytes': 6378, 'candidateSHA256': 'fae28f356a14f816797a46724d584458a20f0870925ec08822d87ebfa3cb92f0', 'edits': [{'lineEnd': 2, 'lineStart': 2, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 62, 'sourceSpanSHA256': '300f02fa097199e0f43a3583134aa4762a1ac8bc6647e75614677f631ce6ed70'}, {'lineEnd': 55, 'lineStart': 53, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 34, 'sourceSpanSHA256': 'c3f235cffb5051f72964a3fd213379688b1bc19c3b950bf48c61dbc49c4137bb'}, {'lineEnd': 60, 'lineStart': 57, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 248, 'sourceSpanSHA256': '8ada262ea148e39394809a65847c01a5e85ff583357721ba7365f37d5e6c2eb4'}, {'lineEnd': 80, 'lineStart': 62, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 399, 'sourceSpanSHA256': '6eb9afef53682b132a6d46f7a4fb7744acd62e59ae3c6bbc542c175b990c1f10'}], 'inertBodySHA256': '77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87'}, 92: {'ordinal': 92, 'path': 'supabase/migrations/20260519191235_.sql', 'bytes': 1054, 'sha256': '6a8b029c69f85cc13bf9f2a6ea33448b7fe8f07dae1999a689c4a4a9aa5f744f', 'decision': 'HOLD_ANCHORED_DERIVATIVE', 'candidateBytes': 319, 'candidateSHA256': 'ff9607622b0d5ed3841e551de2f9c7030b11cb510ad295ac7e15535a737478ce', 'edits': [{'lineEnd': 8, 'lineStart': 1, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 244, 'sourceSpanSHA256': '8ab2fca343c049e33c9f43a2edc4718f7e563b046f96b5d01cc34dec3db7d620'}, {'lineEnd': 18, 'lineStart': 17, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 21, 'sourceSpanSHA256': '7a00be56c847414bb1626438c1c23cf07ea7c6f3761b58b651cb68017a82495d'}, {'lineEnd': 22, 'lineStart': 20, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 140, 'sourceSpanSHA256': '54501f353a0ed747e79dcb1a48f9bd092c9cb565e21cdb04e8ab9b6642f24e01'}, {'lineEnd': 39, 'lineStart': 24, 'operation': 'OMIT_ANCHORED_SPAN', 'sourceSpanBytes': 330, 'sourceSpanSHA256': '75d5faaa34ac27312a90a72c2ad65f833ebf5b6820d76e21027edf99eb367864'}], 'inertBodySHA256': '77629852058fe910fc54e7f4648900ff9d24b6ca7d01f5665683e133d81a5f87'}}
def digest(b):return hashlib.sha256(b).hexdigest()
def require(value):
    if value is not True:raise ValueError('anchor mismatch')
def plan(ordinal):
    require(ordinal in PINS)
    raw=Path(__file__).with_name('j49-expected-metadata.json').read_bytes()
    require(digest(raw)==MODEL_SHA)
    model=json.loads(raw)
    require(model['executionApproved'] is False and model['finalOrdinal']==101 and model['conditionalDerivativeOrdinals']==[60,90,92])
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
    require(len(sys.argv)==3 and sys.argv[1] in ('proof','stream') and sys.argv[2] in ('90','92'))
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
