"""J81 held new exact staged chat object projection, only after actual209."""
import j80_complement_held as prior
import j61_catalog as cat
import j77_pg_metadata_held as ph
import j81_publication_chat_held as q
ck=prior.ck
keys_ok=prior.keys_ok
def stmt(keys):
 return prior.stmt(keys)
def logical_keys(i):
 ck(type(i)is int and i in (209,210,211,212))
 out=prior.logical_keys(209)+((("trigger","storage","objects",q.NAME),)if i>=211 else())
 ck(len(set(out))==len(out));return out
def logical_sql(i):
 ks=logical_keys(i)
 text=cat._QUERY;anchor="FROM facts\n ),"
 ck(text.count(anchor)==1)
 test=" OR ".join("("+" AND ".join(n+"="+ph.lit(v)for n,v in zip(("k","s","t","x"),r))+")"for r in ks)
 return (b"SET LOCAL search_path=pg_catalog;\n"+text.replace(anchor,"FROM facts WHERE NOT ("+test+")\n ),").encode(),cat._CAP)
def run(*_):raise ValueError("Held until actual209 and exact same-run closure")
