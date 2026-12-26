"""J46B reviewed prefix source hash admission and fixed plan output only."""
import hashlib,json,os,stat,sys
from pathlib import Path
MODEL_SHA="6a0120aabd0b3b8fef39bd69395ace01984db6e430ccd1699eca5486ef21ea58"
MODEL=".github/hypou-disposable-backend/j46b-expected-metadata.json"
TOOLS={".github/hypou-disposable-backend/"+n for n in ("j46b-app-prefix.sh","j44-app-check.py","j46b-prefix-check.py","j46b-observed-adapter.py","j46b-expected-metadata.json","exact_deparse.py")}
def checked_model(root):
    b=(root/MODEL).read_bytes()
    assert hashlib.sha256(b).hexdigest()==MODEL_SHA
    model=json.loads(b)
    rows=model["receipts"]
    assert model["finalOrdinal"]==59 and len(rows)==59
    assert model["executionApproved"] is False
    assert [r["ordinal"] for r in rows]==list(range(1,60))
    assert [r["ordinal"] for r in rows if r["decision"]=="PRESERVE_BYTES"]==[1,3,5,7,16,20,22,24,26,28,30,32,34,38,40,44,46,48,54,56,58]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_EMPTY_ONLY_PRESERVE_BYTES"]==[36,52]
    assert [(r["ordinal"],r["canonicalOrdinal"]) for r in rows if r["decision"]=="HOLD_DUPLICATE_OF_CONDITIONAL"]==[(37,36),(53,52)]
    assert len({r["path"] for r in rows})==59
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
    assert hashlib.sha256((root/".github/hypou-disposable-backend/exact_deparse.py").read_bytes()).hexdigest()=="9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc"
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
