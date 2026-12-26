"""J46A reviewed prefix source hash admission and fixed plan output only."""
import hashlib,json,os,stat,sys
from pathlib import Path
MODEL_SHA="f9c2ce398216d76c84d1667c0c4447e38bac53c123ac5100e7959c66ca419b01"
MODEL=".github/hypou-disposable-backend/j46a-expected-metadata.json"
TOOLS={".github/hypou-disposable-backend/"+n for n in ("j46a-app-prefix.sh","j44-app-check.py","j46a-prefix-check.py","j46a-observed-adapter.py","j46a-expected-metadata.json")}
def checked_model(root):
    b=(root/MODEL).read_bytes()
    assert hashlib.sha256(b).hexdigest()==MODEL_SHA
    model=json.loads(b)
    rows=model["receipts"]
    assert model["finalOrdinal"]==53 and len(rows)==53
    assert model["executionApproved"] is False
    assert [r["ordinal"] for r in rows]==list(range(1,54))
    assert [r["ordinal"] for r in rows if r["decision"]=="PRESERVE_BYTES"]==[1,3,5,7,16,20,22,24,26,28,30,32,34,38,40,44,46,48]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_EMPTY_ONLY_PRESERVE_BYTES"]==[36,52]
    assert [(r["ordinal"],r["canonicalOrdinal"]) for r in rows if r["decision"]=="HOLD_DUPLICATE_OF_CONDITIONAL"]==[(37,36),(53,52)]
    assert len({r["path"] for r in rows})==53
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
                assert r["ordinal"] in (9,11,13,14,18,42,50) and r["reason"]=="HISTORICAL_DATA_REVIEW"
if __name__=="__main__":
    assert sys.argv[1:]==["sources"]
    verify_sources(Path.cwd())
