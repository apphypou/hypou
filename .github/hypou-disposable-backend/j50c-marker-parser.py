"""Source-static diagnostic marker parser. Emits only a fixed enum; no SQL or DB."""
import sys
MARKERS=(b'HYPOU_J50C_PRE_OK\n',b'HYPOU_J50C_SOURCE_OK\n',b'HYPOU_J50C_POST_OK\n')
PREFIX={b'':'pre_not_confirmed',MARKERS[0]:'pre_confirmed',MARKERS[0]+MARKERS[1]:'source_confirmed',b''.join(MARKERS):'post_confirmed'}
MAX=sum(map(len,MARKERS))
def parse(stream):
    # Read at most the complete expected sequence plus one byte. Unexpected
    # content, extra/duplicate/out-of-order markers or truncated lines fail closed.
    data=stream.read(MAX+1)
    return PREFIX.get(data,'invalid_markers')
def classify(marker_state,process_success):
    if marker_state=='post_confirmed' and process_success is True:
        return 'committed'
    if marker_state=='invalid_markers':return 'invalid_markers'
    if marker_state=='post_confirmed':return 'commit_or_transport_unconfirmed'
    if marker_state=='source_confirmed':return 'post_unconfirmed'
    if marker_state=='pre_confirmed':return 'source_unconfirmed'
    if marker_state=='pre_not_confirmed':return 'pre_unconfirmed'
    return 'invalid_markers'
if __name__=='__main__':
    # Only fixed labels leave parser, never raw stdout (even malformed input).
    try:
        if len(sys.argv)!=1:raise ValueError
        result=parse(sys.stdin.buffer)
        sys.stdout.write(result+'\n')
    except Exception:
        sys.stdout.write('invalid_markers\n')
        raise SystemExit(1)
