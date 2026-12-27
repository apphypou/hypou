"""J58 reviewed prefix source hash admission and fixed plan output only."""
import hashlib,json,os,stat,sys
from pathlib import Path
MODEL_SHA="57ff929ed471c12209fdf11bfc6927c5a6560d4c361e00f14018f943099db5ad"
MODEL=".github/hypou-disposable-backend/j58-expected-metadata.json"
TOOLS={".github/hypou-disposable-backend/"+n for n in ('j57-expected-metadata.json','j58_exact_deparse.py','j58-marker-parser.py',"j58-app-prefix.sh","j44-app-check.py","j58-prefix-check.py","j58-observed-adapter.py","j47-expected-metadata.json","j49-expected-metadata.json","j52-expected-metadata.json","j53-expected-metadata.json","j58-expected-metadata.json","j56_exact_deparse.py","j55_exact_deparse.py","j54_exact_deparse.py","j53_exact_deparse.py","j51_exact_deparse.py","array_deparse.py","exact_deparse.py","correlated_deparse.py","anchor_proof.py","j47-anchor-stream.py","j49-anchor-stream.py","j50c-marker-parser.py","j52-anchor-stream.py","j53-anchor-stream.py","j54-marker-parser.py","j57-anchor-stream.py","j57-marker-parser.py")}
def checked_model(root):
    b=(root/MODEL).read_bytes()
    assert hashlib.sha256(b).hexdigest()==MODEL_SHA
    model=json.loads(b)
    rows=model["receipts"]
    assert model["finalOrdinal"]==135 and len(rows)==135
    assert model["executionApproved"] is False
    prior=(root/".github/hypou-disposable-backend/j47-expected-metadata.json").read_bytes()
    assert hashlib.sha256(prior).hexdigest()=="6b601ff60ce90635f214c29f5600a55e87852fbd8df698ab25c1cf7cc57a6258"
    assert json.loads(prior)["receipts"]==rows[:73]
    prior49=(root/".github/hypou-disposable-backend/j49-expected-metadata.json").read_bytes()
    assert hashlib.sha256(prior49).hexdigest()=="d39172e041a6a97a4c0ba383b20d2dca9c0bdfcab6d7e935d2b8aa826864c72b"
    assert json.loads(prior49)["receipts"]==rows[:101]
    prior52=(root/".github/hypou-disposable-backend/j52-expected-metadata.json").read_bytes()
    assert hashlib.sha256(prior52).hexdigest()=="57325e2b2b295e368caffb4bbd1d3132e08dc5b04f776bfaf245c052d979a5a3"
    assert json.loads(prior52)["receipts"]==rows[:114]
    prior53=(root/".github/hypou-disposable-backend/j53-expected-metadata.json").read_bytes()
    assert hashlib.sha256(prior53).hexdigest()=="3949f681d22df2707870a55ac1be6e0faecc556cf409b31f29453b3bd3c6c9a6"
    assert json.loads(prior53)["receipts"]==rows[:117]
    assert hashlib.sha256(json.dumps(rows[:107],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="e1cbb3acb2782907e0f451267dfb36a23546090272f737e3e77d8dcd92b3b6af"
    assert hashlib.sha256(json.dumps(rows[:89],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="6fadeb258ab9be6678e845c7d688069c5b15f69334230380079de8180f132e19"
    assert [r["ordinal"] for r in rows]==list(range(1,136))
    assert [r["ordinal"] for r in rows if r["decision"]=="PRESERVE_BYTES"]==[1,3,5,7,16,20,22,24,26,28,30,32,34,38,40,44,46,48,54,56,58,62,64,66,72,78,80,82,84,86,88,94,96,98,104,106,108,110,111,113,114,116,117,118,120,121,122,123,124,125,126,127,129,132,134,135]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_EMPTY_ONLY_PRESERVE_BYTES"]==[36,52,74,76,102,119,130,133]
    assert [(r["ordinal"],r["canonicalOrdinal"]) for r in rows if r["decision"]=="HOLD_DUPLICATE_OF_CONDITIONAL"]==[(37,36),(53,52),(61,60),(75,74),(77,76),(91,90),(93,92),(103,102)]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_ANCHORED_DERIVATIVE"]==[60,90,92,112,115,128]
    assert [r["ordinal"] for r in rows if r["decision"]=="HOLD_LOCAL_NOTIFY_NO_LISTENER_PRESERVE_BYTES"]==[109]
    assert hashlib.sha256(json.dumps(rows[:111],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="c885cce7c2f8c826a7e3a789f2f7af4935e6279088e0d9c6a3bf9fa0f3f1538a"
    assert hashlib.sha256(json.dumps(rows[:114],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="1d337c580f2778c1aa44f5b4bbe6cde329de95255b642eaff84857acc9988664"
    assert hashlib.sha256(json.dumps(rows[:122],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="1469a66af49c4fbe4dd5b7a12b69bce9fa975dd5d3328d635d40d34efb9d1271"
    assert hashlib.sha256(json.dumps(rows[:125],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="8902de94a8e5047e7f6a55e9324e813274a712c15ca92a7c5a506b7ce79367b2"
    assert hashlib.sha256(json.dumps(rows[:127],sort_keys=True,separators=(",",":")).encode()).hexdigest()=="3e6473ec9a1d36dbb5be1e33896cfa4dc26614cb54a8b0dd6bbca11e060f2559"
    assert model["conditionalExplicitNoopOrdinals"]==[131] and [r["ordinal"] for r in rows if r["decision"]=="HOLD_EXPLICIT_NOOP_OMISSION"]==[131]
    assert model["checkpoints"]["130"]==model["checkpoints"]["131"]
    prior57=(root/".github/hypou-disposable-backend/j57-expected-metadata.json").read_bytes()
    assert hashlib.sha256(prior57).hexdigest()=="ddcfc05db0a8ea9018ff78215f5ccff6439d71f01edacc87d87ab4ce2083c4d0"
    assert json.loads(prior57)["receipts"]==rows[:130]
    assert len({r["path"] for r in rows})==135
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
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j57-marker-parser.py").read_bytes()).hexdigest()=="29fba8cd259f5e79833838affc4979ff2691d54c8801de5970001aebae4348db"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j57-anchor-stream.py").read_bytes()).hexdigest()=="9cd8e690db85e690d3a7c3368480e512078950e4cac853599a945ef645be4424"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j56_exact_deparse.py").read_bytes()).hexdigest()=="6e5e91f734cc2326d426b06d73b2e360f098cbbcefc78eaebbe55a4d6250dd58"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j55_exact_deparse.py").read_bytes()).hexdigest()=="67289ce23c7ce4fa0008ebb2ddf2e7c16d6e29494ac2cc0cb06c1e7ada91a04a"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j54_exact_deparse.py").read_bytes()).hexdigest()=="eae78c2afdd6500ed594c65360ede628d4ea494a9d9147b0ed02840667d51d22"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j54-marker-parser.py").read_bytes()).hexdigest()=="17afbc00869af81b590f7585e7a9ee844e5b22bcce9cbf9b4a7e3c7fc369673c"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j58-observed-adapter.py").read_bytes()).hexdigest()=="a53cea5d0c592468b2507ec65d31219617b3bf375ab63dc20e83253c8b872f40"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j53_exact_deparse.py").read_bytes()).hexdigest()=="8ec380778cfc215f4cb4015335b3af32b673d74179ca3ebd71bdff277c5d354b"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j53-anchor-stream.py").read_bytes()).hexdigest()=="632708cd0e7836356452a6be14cbcad2d997104a6c4e18751a9b8ad379ab4511"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j52-anchor-stream.py").read_bytes()).hexdigest()=="f36d3823ca5753016cb4977ab66ab73713e0b0a5ca8a7d6982f67ccba1ccdc47"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j51_exact_deparse.py").read_bytes()).hexdigest()=="952c7ad6e81c9d1f64a14aa55d9508ea10a4d755efe455e7baef743d1151f0e7"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j50c-marker-parser.py").read_bytes()).hexdigest()=="f64ed1a357a45881d2a2d80eb25ff81a62a577878f56b01b253b4607a0dac476"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j49-anchor-stream.py").read_bytes()).hexdigest()=="e4d91f912ce9efa336fff2b640aa8fa025c951bb8e2dced8a54ff2659eb94fd6"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/array_deparse.py").read_bytes()).hexdigest()=="bb5cebd8961e2c3f06abcec9681cc1d367661a3d0effbdd44b0a0fdcf4db8c47"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j47-anchor-stream.py").read_bytes()).hexdigest()=="8255e4d0f5bbe0650cf5325d367baaf46cbd329b0190e9b3c40c9d58dd20c962"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/anchor_proof.py").read_bytes()).hexdigest()=="2571b5ddf6d30a950d77c8b152f23a69365f9111518644212d74460bedbb06b0"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/correlated_deparse.py").read_bytes()).hexdigest()=="00db0e23e9e1ec0f0119ac7311cdc78be287a324ecbf09a4306d43c87349212f"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/exact_deparse.py").read_bytes()).hexdigest()=="9e29d4dd2c619aadda443d210e4188c8324f351a31c97b2bae16eaa3fccf20bc"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j57-expected-metadata.json").read_bytes()).hexdigest()=="ddcfc05db0a8ea9018ff78215f5ccff6439d71f01edacc87d87ab4ce2083c4d0"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j58_exact_deparse.py").read_bytes()).hexdigest()=="98c4000f51035562bd91be0949ba219dd7af300fb9045fcb06eab567bbac2ae8"
    assert hashlib.sha256((root/".github/hypou-disposable-backend/j58-marker-parser.py").read_bytes()).hexdigest()=="9c83e221859d3631c7f449433040c3e7039c9a8253f515caa48566d00113a7d6"
    for r in rows:
        b=(root/r["path"]).read_bytes()
        assert len(b)==r["bytes"] and hashlib.sha256(b).hexdigest()==r["sha256"]
        if r["ordinal"]==102:
            assert all(marker not in b for marker in (b"HYPOU_J50C_PRE_OK",b"HYPOU_J50C_SOURCE_OK",b"HYPOU_J50C_POST_OK"))
            span=b"".join(b.splitlines(keepends=True)[202:207])
            assert len(span)==221 and hashlib.sha256(span).hexdigest()=="e3915a9f224bb7223484e2a3d8e66a9620fb77015fa3c92824089e4906ff28f9"
        if r["ordinal"]==109:
            span=b.splitlines(keepends=True)[13]
            assert len(span)==31 and hashlib.sha256(span).hexdigest()=="6a2729a015ff12444448f22f283050831d3771e676dd0f229790b0a75790b9d7"
        if r["ordinal"]==110:
            for start,end in ((28,35),(43,50),(58,65)):
                span=b"".join(b.splitlines(keepends=True)[start-1:end])
                assert len(span)==270 and hashlib.sha256(span).hexdigest()=="eb2a328f70350ffc3e0b6846bc67081b3e764b2d721382d6ef0c6b47d5e1dc58"
        if r["ordinal"]==116:
            for start,end in ((23,30),(33,40)):
                span=b"".join(b.splitlines(keepends=True)[start-1:end])
                assert len(span)==259 and hashlib.sha256(span).hexdigest()=="fc130a55afead7ba2047861204bc971694f291987a52209c4b2f2e3a2105553e"
        if r["ordinal"]==118:
            span=b"".join(b.splitlines(keepends=True)[133:138])
            assert len(span)==157 and hashlib.sha256(span).hexdigest()=="e189c26edfadb705de7d819acf6dcca84b8aa9f0f971cbb8cac056ed5a6e26be"
        if r["ordinal"]==119:
            assert all(marker not in b for marker in (b"HYPOU_J54_PRE_OK",b"HYPOU_J54_SOURCE_OK",b"HYPOU_J54_POST_OK"))
            span=b"".join(b.splitlines(keepends=True)[2:15])
            assert len(span)==466 and hashlib.sha256(span).hexdigest()=="9576d4aaa6f14199e9f79adc66de1a767ae491e4324fb2681ccb4b89b72f6a13"
        if r["ordinal"]==131:
            lines=b.splitlines(keepends=True)
            assert len(lines)==29 and lines[1]==b"\n"
            spans=[(lines[0],62,"94dd17bbd06c6403a99005ae9fdf9cfaade0ca6221f0c1cee864534df7a3fadc"),(b"".join(lines[2:]),1004,"d61ac94327c8b3c6acbbdaec2a1cdf3107142b1d3083cd85bd91e7549ff131c4"),(b"".join(lines[:2]),63,"1bdb9afdafd649d850a312e35ec2566e674a9a683fd190d2fb7d17138cf34509"),(lines[1],1,"01ba4719c80b6fe911b091a7c05124b64eeece964e09c058ef8f9805daca546b")]
            assert all(len(s)==n and hashlib.sha256(s).hexdigest()==h for s,n,h in spans)
        if r["ordinal"]==133:
            span=b"".join(b.splitlines(keepends=True)[5:9])
            assert len(span)==136 and hashlib.sha256(span).hexdigest()=="6e20a088d95b795657e3fdb5b01c4657736022a98ad6df0d1f5afc8ed1f08f0d"
            assert all(x not in b for x in (b"HYPOU_J58_PRE_OK",b"HYPOU_J58_SOURCE_OK",b"HYPOU_J58_POST_OK"))
        if r["ordinal"]==130:
            span=b"".join(b.splitlines(keepends=True)[37:43])
            assert len(span)==244 and hashlib.sha256(span).hexdigest()=="7bdc276edd4e2bb7b2478a811bda22e09e3d6438700ec5645ea6cd9ac50161dd"
            assert all(x not in b for x in (b"HYPOU_J57_PRE_OK",b"HYPOU_J57_SOURCE_OK",b"HYPOU_J57_POST_OK"))
        if r["decision"]=="OMIT_REVIEWED_DUPLICATE_OR_HISTORIC_DML":
            can=r["canonicalOrdinal"]
            if can is not None:
                assert 1<=can<r["ordinal"]
            else:
                assert r["ordinal"] in (9,11,13,14,18,42,50,68,70,100) and r["reason"]=="HISTORICAL_DATA_REVIEW"
if __name__=="__main__":
    assert sys.argv[1:]==["sources"]
    verify_sources(Path.cwd())
