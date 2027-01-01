"""Held exact J79 seal of a fully verified fresh J78 stage201 frame."""
import hashlib
import j78_200_201_held as p
import j78_handoff_digest_held as hd
ck=hd.ck
def fingerprint(v):
 ck(type(v)is tuple and len(v)==8 and type(v[0])is int and v[0]==201 and type(v[1])is p.Receipt and v[1].stage==201)
 raw=hd.encode(hd.canon(v)).encode("ascii");ck(0<len(raw)<=16000000)
 return hashlib.sha256(b"HYPOU-J79-r201-v1\0"+raw).hexdigest()
def verify(v,seal):
 ck(fingerprint(v)==hd.validate_hex(seal));return True
