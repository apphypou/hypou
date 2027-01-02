"""Held #210–212 admission only. No SQL executor or application-call provider.
Actual raw209 and strict same-run 210 pre-membership plus 212 omission required."""
import hashlib
PINS=[{"ordinal":210,"path":"supabase/migrations/20261107234000_restore_ratings_realtime.sql","full":[268,"4ca2003a69bba1619b0763013f4650693a422f77b6f252f47d1d0fa95eafe568","ba5019073e542cd361452358dfa3b45b772e40ee"],"lines":12,"derivative":[268,"4ca2003a69bba1619b0763013f4650693a422f77b6f252f47d1d0fa95eafe568","ba5019073e542cd361452358dfa3b45b772e40ee"],"body":[],"omissions":[]},{"ordinal":211,"path":"supabase/migrations/20261107235000_queue_abandoned_chat_uploads.sql","full":[1030,"6f948e2c54539739c8a70ca7b6b1091c8c1ed116be604c6c7c48a2a8ae62ab8a","92e33e85cb8bdb43230b175bbfeea134be439afb"],"lines":35,"derivative":[1015,"71be2f68977624c3a70c35028ca7bc567af58f73749b96f0c59bf68d4d660783","4977b650a07f318ea119707624f78e50972a5fdd"],"body":[[414,"090441341a733b163165cfba5e1d64a1f1e072d2fd3dee739af24f22944857a8","1f8d83101420f5136ccb03c8ab1a35924a6c1814"]],"omissions":[[1,1,7,"b3c34a6baecf4bc98f21f56f9f1fc003051b61aaec14fcd8d7e80b6341f2ecce","1775571fa7172420567aa60cc0d74a320a3de221"],[35,35,8,"e83e8c1f4ad612a5bd92067c29bdb9b1597fd541ebed41026079aabd6a4a5bf3","87ef767444198f9f726259786db121a8e2f5b6ea"]]},{"ordinal":212,"path":"supabase/migrations/20261108000000_backfill_abandoned_chat_uploads.sql","full":[731,"7ad593c0bc39991bb0046178c70964dcec319411b004e45cffdb2ba71ba60f35","5fd5f92714f73930538edb8984e0390fdad1b59f"],"lines":22,"derivative":None,"body":[],"omissions":[[1,22,731,"7ad593c0bc39991bb0046178c70964dcec319411b004e45cffdb2ba71ba60f35","5fd5f92714f73930538edb8984e0390fdad1b59f"]]}]
def ck(v):
    if v is not True:raise ValueError("J81 source not admitted")
def pin(i):
    ck(type(i)is int and i in(210,211,212));return PINS[i-210]
def digest(v):return [len(v),hashlib.sha256(v).hexdigest(),hashlib.sha1(b"blob "+str(len(v)).encode("ascii")+b"\0"+v).hexdigest()]
def admit(i,b):
    x=pin(i);ck(type(b)is bytes and digest(b)==x["full"]and b"\r"not in b and b"\0"not in b)
    ls=b.splitlines(keepends=True);ck(len(ls)==x["lines"]and b"".join(ls)==b and all(l.endswith(b"\n")for l in ls))
    if i==210:
        # Exact original conditional DO; caller must independently prove its
        # pg_publication_tables predicate false (ratings already present) in
        # the same transaction before admission; no publication mutation expected.
        ck(digest(b)==x["derivative"]and b.startswith(b"DO $$\n")and b.endswith(b"$$;\n"))
        return "guarded_existing_membership_noop",b
    if i==212:
        # Historical top-level INSERT, never send original or derivative.
        ck(len(x["omissions"])==1 and x["omissions"][0][:2]==[1,len(ls)]and digest(b)==x["omissions"][0][2:])
        return "digest_only_no_source_sql",None
    ck(b.startswith(b"BEGIN;\n")and b.endswith(b"COMMIT;\n"))
    left,right=x["omissions"];ck(left[:2]==[1,1]and right[:2]==[len(ls),len(ls)]and digest(ls[0])==left[2:]and digest(ls[-1])==right[2:])
    d=b"".join(ls[1:-1]);ck(digest(d)==x["derivative"])
    body=d.split(b"$$");ck(len(body)==3 and digest(body[1])==x["body"][0])
    return "dormant_trigger_ddl",d
def run(*_):raise ValueError("Held until actual raw209, independent full sterile controller")
