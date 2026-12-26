"""J48 reviewed prefix source hash admission and fixed plan output only."""
import hashlib,json,os,stat,sys
from pathlib import Path
MODEL_SHA="3d412e71ad2b049a717d36cf391ccffe153c84c4e16fdd330406fbfdbfc2a477"
MODEL=".github/hypou-disposable-backend/j48-expected-metadata.json"
TOOLS={".github/hypou-disposable-backend/"+n for n in ("j48-app-prefix.sh","j44-app-check.py","j48-prefix-check.py","j48-observed-adapter.py","j47-expected-metadata.json","j48-expected-metadata.json","array_deparse.py","exact_deparse.py","correlated_deparse.py","anchor_proof.py","j47-anchor-stream.py")}
def checked_model(root):
    b=(root/MODEL).read_bytes()
    assert hashlib.sha256(b).hexdigest()==MODEL_SHA
    model=json.loads(b)
    rows=model["receipts"]
    assert model["finalOrdinal"]==89 and len(rows)==89
    assert model["executionApproved"] is False
    prior=(root/".github/hypou-disposable-backend/j47-expected-metadata.json").read_bytes()
    assert hashlib.sha256(prior).hexdigest()=="6b601ff60ce90635f214c29f5600a55e87852fbd8df698ab25c1cf7cc57a6258"
    assert json.loads(prior)["receipts"]==rows[:73]
    assert [r["ordinal"] for r in rows]==list(range(1,90))
    assert [r["ordinal"] for r in rows if r["decision"]=="PRESERVE_BYTES"]==[1,3,5,7,16,20,22,24,26,28,30,32,34,38,40,44,46,48,54,56,58,62,64,66,72,78,80,82,84,86,88]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_EMPTY_ONLY_PRESERVE_BYTES"]==[36,52,74,76]
    assert [(r["ordinal"],r["canonicalOrdinal"]) for r in rows if r["decision"]=="HOLD_DUPLICATE_OF_CONDITIONAL"]==[(37,36),(53,52),(61,60),(75,74),(77,76)]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_ANCHORED_DERIVATIVE"]==[60]
    assert len({r["path"] for r in rows})==89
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
    assert hashlib.sha256((root/".github/hypou-disposable-backend/array_deparse.py").read_bytes()).hexdigest()=="2c2b75c2589568bb5a4e0706ea5c83cdf41ea6aec02f70862ba623ea56841a1d"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j47-anchor-stream.py").read_bytes()).hexdigest()=="8255e4d0f5bbe0650cf5325d367baaf46cbd329b0190e9b3c40c9d58dd20c962"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/anchor_proof.py").read_bytes()).hexdigest()=="2571b5ddf6d30a950d77c8b152f23a69365f9111518644212d74460bedbb06b0"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/correlated_deparse.py").read_bytes()).hexdigest()=="00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/exact_deparse.py").read_bytes()).hexdigest()=="9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc"
    for r in rows:
        b=(root/r["path"]).read_bytes()
        assert len(b)==r["bytes"] and hashlib.sha256(b).hexdigest()==r["sha256"]
        if r["decision"]=="OMIT_REVIEWED_DUPLICATE_OR_HISTORIC_DML":
            can=r["canonicalOrdinal"]
            if can is not None:
                assert 1<=can<r["ordinal"]
            else:
                assert r["ordinal"] in (9,11,13,14,18,42,50,68,70) and r["reason"]=="HISTORICAL_DATA_REVIEW"
if __name__=="__main__":
    assert sys.argv[1:]==["sources"]
    verify_sources(Path.cwd())
