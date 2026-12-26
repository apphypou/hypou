"""J45 reviewed prefix source hash admission and fixed plan output only."""
import hashlib,json,os,stat,sys
from pathlib import Path
MODEL_SHA="d6672f767fa0d734f60490976f6e0d5ad788820d9f3f27054f6da4cace12dd2e"
MODEL=".github/hypou-disposable-backend/j45-expected-metadata.json"
TOOLS={".github/hypou-disposable-backend/"+n for n in ("j45-app-prefix.sh","j44-app-check.py","j45-prefix-check.py","j45-observed-adapter.py","j45-expected-metadata.json")}
def checked_model(root):
    b=(root/MODEL).read_bytes()
    assert hashlib.sha256(b).hexdigest()==MODEL_SHA
    model=json.loads(b)
    rows=model["receipts"]
    assert model["finalOrdinal"]==35 and len(rows)==35
    assert model["executionApproved"] is False
    assert [r["ordinal"] for r in rows]==list(range(1,36))
    assert [r["ordinal"] for r in rows if r["decision"]=="PRESERVE_BYTES"]==[1,3,5,7,16,20,22,24,26,28,30,32,34]
    assert len({r["path"] for r in rows})==35
    assert all(r["path"].startswith("supabase/migrations/") and Path(r["path"]).name.endswith(".sql") and len(Path(r["path"]).parts)==3 for r in rows)
    return model
def verify_sources(root):
    rows=checked_model(root)["receipts"]
    expected={r["path"] for r in rows}|TOOLS
    dirs_allowed={str(p) for x in expected for p in Path(x).parents if str(p)!="."}
    seen=set()
    for here,dirs,files in os.walk(root,followlinks=False):
        rel=Path(here).relative_to(root)
        if str(rel)=="." and ".git" in dirs:
            assert not (root/".git").is_symlink(); dirs.remove(".git")
        for n in dirs:
            p=Path(here)/n; assert str(p.relative_to(root)) in dirs_allowed and not p.is_symlink()
        for n in files:
            p=Path(here)/n; path=str(p.relative_to(root))
            assert path in expected and path not in seen and stat.S_ISREG(p.lstat().st_mode) and not p.is_symlink()
            seen.add(path)
    assert seen==expected
    for r in rows:
        b=(root/r["path"]).read_bytes()
        assert len(b)==r["bytes"] and hashlib.sha256(b).hexdigest()==r["sha256"]
        if r["decision"]=="OMIT_REVIEWED_DUPLICATE_OR_HISTORIC_DML":
            can=r["canonicalOrdinal"]
            if can is not None:
                assert 1<=can<r["ordinal"]
            else:
                assert r["ordinal"] in (9,11,13,14,18) and r["reason"]=="HISTORICAL_DATA_REVIEW"
if __name__=="__main__":
    assert sys.argv[1:]==["sources"]
    verify_sources(Path.cwd())
