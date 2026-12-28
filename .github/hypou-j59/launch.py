"""Entry only for fully assembled hash-pinned J59 package; missing component is terminal."""
import control, bucket_runtime, physical, logical, stock
class Combined:
    components=('physical','logical','stock')
    def __init__(self):
        self.checkers=(physical,logical,stock)
        self.pending=None
    def frames(self,phase):
        if self.pending is not None:raise ValueError('unconfirmed frames')
        parts=tuple(c.frames(phase) for c in self.checkers)
        if any(type(p) is not tuple or not p for p in parts):raise ValueError('missing frames')
        self.pending=phase,tuple(len(p) for p in parts)
        return tuple(f for p in parts for f in p)
    def accept(self,phase,lines):
        if self.pending is None:raise ValueError('no pending frames')
        want,lengths=self.pending
        if want!=phase or type(lines) is not tuple or len(lines)!=sum(lengths):raise ValueError('incomplete frames')
        offset=0
        for c,n in zip(self.checkers,lengths,strict=True):
            control.note(phase,self.components[self.checkers.index(c)])
            if c.accept(phase,lines[offset:offset+n]) is not True:raise ValueError('unconfirmed component')
            offset+=n
        self.pending=None
        return True
def run(root,cid,work,origin,mode):
    control.note("setup","stock_seed")
    if stock.seed(origin) is not True:raise ValueError('stock origin unconfirmed')
    return control.run(root,cid,work,Combined(),bucket_runtime,mode)
