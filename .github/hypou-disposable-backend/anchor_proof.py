"""Source-only J47 #60 anchored digest proof. Never emits or executes SQL."""
import hashlib,json,sys
from pathlib import Path
MODEL_SHA='6b601ff60ce90635f214c29f5600a55e87852fbd8df698ab25c1cf7cc57a6258'
RAW_SHA='ef599995181ed4deff1c0d44da1f7243ad73c38706efe203791da943dbbc44bd'
RAW_SIZE=1221
SPAN_SHA='6bad1c11c0d9547ff54a27a0006c49c2be08eb0a663181e85936efe62803fd37'
SPAN_SIZE=153
CANDIDATE_SHA='3063a505381d381e5c972818ed4b38d12c91a015fe73e66ed54242b1b2e3b028'
CANDIDATE_SIZE=1068
PATH='supabase/migrations/20260414203744_.sql'
def h(x):return hashlib.sha256(x).hexdigest()
def require(x):
    if x is not True:raise ValueError('anchor mismatch')
def verify(raw,receipt):
    # Manifest is checked independently in main; these constants independently
    # bind the reviewed path, span and derivative. A changed plan cannot widen
    # the omit interval or trigger output of raw source text.
    require(receipt['ordinal']==60 and receipt['path']==PATH and receipt['bytes']==RAW_SIZE and receipt['sha256']==RAW_SHA)
    require(receipt['decision']=='HOLD_ANCHORED_DERIVATIVE' and receipt['candidateBytes']==CANDIDATE_SIZE and receipt['candidateSHA256']==CANDIDATE_SHA)
    require(receipt['edits']==[dict(lineEnd=37,lineStart=36,operation='OMIT_ANCHORED_SPAN',sourceSpanBytes=SPAN_SIZE,sourceSpanSHA256=SPAN_SHA)])
    require(len(raw)==RAW_SIZE and h(raw)==RAW_SHA)
    # splitlines(keepends=True) preserves original bytes; no decode, trim, line
    # ending normalization or global text replacement. The only approved span
    # comprises inclusive one-indexed source lines 36 and 37.
    lines=raw.splitlines(keepends=True)
    require(len(lines)>=37 and sum(map(len,lines))==len(raw))
    require(h(b''.join(lines))==RAW_SHA)
    span_digest=hashlib.sha256();candidate_digest=hashlib.sha256()
    span_bytes=0;candidate_bytes=0;span_count=0
    for number,line in enumerate(lines,1):
        if 36<=number<=37:
            span_digest.update(line);span_bytes+=len(line);span_count+=1
        else:
            candidate_digest.update(line);candidate_bytes+=len(line)
    require(span_count==2 and span_bytes==SPAN_SIZE and span_digest.hexdigest()==SPAN_SHA)
    require(candidate_bytes==CANDIDATE_SIZE and candidate_digest.hexdigest()==CANDIDATE_SHA)
    require(candidate_bytes+span_bytes==RAW_SIZE)
    # A metadata-only receipt: no SQL, no original seed, no candidate stream.
    return dict(ordinal=60,sourceSize=RAW_SIZE,sourceSHA256=RAW_SHA,omittedLines=[36,37],omittedSize=SPAN_SIZE,omittedSHA256=SPAN_SHA,candidateSize=CANDIDATE_SIZE,candidateSHA256=CANDIDATE_SHA,rawSourceVerified=True,spanVerified=True,remainingBytesVerified=True,executionApproved=False,sqlGenerated=False,sqlExecuted=False)
def check_model(path):
    b=Path(path).read_bytes();require(h(b)==MODEL_SHA)
    m=json.loads(b);require(m['executionApproved'] is False and m['finalOrdinal']==73 and len(m['receipts'])==73)
    require([x['ordinal'] for x in m['receipts']]==list(range(1,74)))
    return m['receipts'][59]
if __name__=='__main__':
    try:
        require(len(sys.argv)==3)
        root=Path(sys.argv[1]);receipt=check_model(sys.argv[2])
        source=root/PATH;require(source.is_file() and not source.is_symlink())
        print(json.dumps(verify(source.read_bytes(),receipt),sort_keys=True))
    except Exception:
        # Never include exception details, source text, or file paths in errors.
        print('anchor_mismatch')
        raise SystemExit(1)
