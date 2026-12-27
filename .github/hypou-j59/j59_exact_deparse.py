"""Source-pinned #136 catalog text grammar; no evaluation or SQL execution."""
import hashlib,importlib.util,re
from pathlib import Path
def req(x):
    if not x:raise ValueError("deparse mismatch")
p=Path(__file__).with_name('exact_deparse.py')
req(hashlib.sha256(p.read_bytes()).hexdigest()=='9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc')
spec=importlib.util.spec_from_file_location('previous_parser',p)
D=importlib.util.module_from_spec(spec);spec.loader.exec_module(D)
def unwrap(tokens):
    t=list(tokens)
    while len(t)>2 and t[0]=='(' and t[-1]==')':
        n=0;closed=False
        for i,x in enumerate(t):
            if x=='(':n+=1
            if x==')':n-=1
            req(n>=0)
            if n==0:closed=i==len(t)-1;break
        if not closed:break
        t=t[1:-1]
    return t
def split(tokens,delim):
    t=unwrap(tokens);n=0;parts=[];start=0
    for i,x in enumerate(t):
        if x=='(':n+=1
        elif x==')':n-=1
        req(n>=0)
        if n==0 and x==delim:parts.append(t[start:i]);start=i+1
    req(n==0);parts.append(t[start:]);req(all(parts));return parts
def is_true(raw):
    req(unwrap(D.tokenize(raw))==['true']);return True
def storage_access(raw,require_owner):
    req(type(require_owner) is bool)
    parts=split(D.tokenize(raw),'and');req(len(parts)==2)
    eq=split(parts[0],'=');req(len(eq)==2)
    req(unwrap(eq[0]) in [['bucket_id'],['objects','.','bucket_id'],['storage','.','objects','.','bucket_id']])
    req(unwrap(eq[1]) in [["'chat-media-private'"],["'chat-media-private'",'::','text'],["'chat-media-private'",'::','pg_catalog','.','text']])
    second=unwrap(parts[1]);req(bool(second));req(second[-1]==')')
    i=second.index('(');req(second[:i] in [['can_access_private_chat_media'],['public','.','can_access_private_chat_media']])
    args=split(second[i+1:-1],',');req(len(args)==2)
    req(unwrap(args[0]) in [['name'],['objects','.','name'],['storage','.','objects','.','name']])
    b='true' if require_owner else 'false';req(unwrap(args[1]) in [[b],[b,'::','boolean'],[b,'::','pg_catalog','.','bool']])
    return True
def view_exact(raw):
    p=D.Parser(raw);p.take('select')
    for i,n in enumerate(D.PROJECTION):
        req(p.ident() in [(n,),('profile_directory',n),('public','profile_directory',n)])
        if i<len(D.PROJECTION)-1:p.take(',')
    p.take('from');req(p.ident() in [('profile_directory',),('public','profile_directory')])
    if p.match('as'):p.take('profile_directory')
    elif p.peek()=='profile_directory':p.pop()
    p.match(';');p.end();return True
def default_exact(raw,expected):
    rules={'text_literal':["'text'"],'null_text':['null'],'false':['false']}
    if expected==[dict(name='p_message_type',type='text',literal='text'),dict(name='p_media_url',type='text',literal=None)]:
        kinds=['text_literal','null_text']
    elif expected==[dict(name='p_referred_by',type='text',literal=None)]:kinds=['null_text']
    elif expected==[dict(name='p_require_owner',type='boolean',literal=False)]:kinds=['false']
    else:raise ValueError('unknown default')
    parts=split(D.tokenize(raw),',');req(len(parts)==len(kinds))
    for part,k in zip(parts,kinds):
        base=rules[k];cast='boolean' if k=='false' else 'text';alias='bool' if k=='false' else 'text'
        req(unwrap(part) in [base,base+['::',cast],base+['::','pg_catalog','.',alias]])
    return expected
