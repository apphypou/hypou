"""Exact source-specific 21 event labels and 2 beta platform labels; metadata-only."""
from pathlib import Path
import hashlib,importlib.util
P=Path(__file__).resolve().parent
def load(name,digest):
    p=P/name
    if hashlib.sha256(p.read_bytes()).hexdigest()!=digest:raise ValueError('prior helper mismatch')
    spec=importlib.util.spec_from_file_location('j58_'+name,p);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
array=load('array_deparse.py','bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47')
prev=load('j56_exact_deparse.py','6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58')
LABELS=prev.LABELS+['tutorial_started','tutorial_step_viewed','tutorial_completed','tutorial_skipped']
def event_exact(raw,labels):
    array.require(labels==LABELS and type(raw) is str and len(raw)<=4096)
    # Only this longer, fixed membership uses a larger token cap to preserve
    # the existing exact pg_catalog-qualified type cast form.
    at=0;tokens=[]
    while at<len(raw):
        if raw[at:].isspace():break
        m=array.TOKEN.match(raw,at);array.require(m is not None)
        s=next(x for x in m.groups() if x is not None);tokens.append(s if s.startswith("'") else s.lower());at=m.end()
        array.require(len(tokens)<=160)
    p=array.Parser(tokens);actual=p.expr('event_name');array.require(p.i==len(p.t) and actual==LABELS);return True
def beta_platform_exact(raw,labels):
    array.require(labels==['ios','android'])
    return array.exact(raw,'platform',labels)
