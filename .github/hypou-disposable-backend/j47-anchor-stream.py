"""Reviewed #60 stream for private psql pipe only; no temp SQL or logs."""
from pathlib import Path
import hashlib,importlib.util,os,stat,sys
PROOF_SHA='2571b5ddf6d30a950d77c8b152f23a69365f9111518644212d74460bedbb06b0'
CANDIDATE_SHA='3063a505381d381e5c972818ed4b38d12c91a015fe73e66ed54242b1b2e3b028'
def digest(b):return hashlib.sha256(b).hexdigest()
def require(value):
    if value is not True:raise ValueError('anchor mismatch')
def main():
    require(len(sys.argv)==1)
    helper=Path(__file__).with_name('anchor_proof.py')
    require(helper.is_file() and not helper.is_symlink() and digest(helper.read_bytes())==PROOF_SHA)
    spec=importlib.util.spec_from_file_location('fixed_anchor_proof',helper)
    proof=importlib.util.module_from_spec(spec);spec.loader.exec_module(proof)
    receipt=proof.check_model(Path(__file__).with_name('j47-expected-metadata.json'))
    fd=os.open(proof.PATH,os.O_RDONLY|os.O_NOFOLLOW)
    with os.fdopen(fd,'rb') as source:
        require(stat.S_ISREG(os.fstat(source.fileno()).st_mode))
        raw=source.read(proof.RAW_SIZE+1)
    evidence=proof.verify(raw,receipt)
    require(evidence['rawSourceVerified'] and evidence['spanVerified'] and evidence['remainingBytesVerified'])
    lines=raw.splitlines(keepends=True)
    candidate=b''.join(line for ordinal,line in enumerate(lines,1) if ordinal not in (36,37))
    require(len(candidate)==1068 and digest(candidate)==CANDIDATE_SHA)
    # All immutable-source and candidate checks have completed before first byte.
    require(sys.stdout.buffer.write(candidate)==len(candidate))
    sys.stdout.buffer.flush()
if __name__=='__main__':
    try:main()
    except Exception:raise SystemExit(1)
