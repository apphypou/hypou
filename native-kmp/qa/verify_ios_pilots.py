#!/usr/bin/env python3
"""Build five independent, offline HYPOU SwiftUI compatibility fixtures; see IOS-CLEANROOM.md."""
import argparse, hashlib, json, os, re, shutil, subprocess, sys
from pathlib import Path
PINS={"Welcome":{"ref":"d77feed8468f1d7daf8037b728142d1b878d62a6","files":[["native-kmp/iosApp/HypouPreviewWelcome.swift","7af97b9ac9cbd0c4abf13f885fb405ba935a5eee"],["native-kmp/iosApp/PresentationPilot/WelcomePilot.swift","44433d05d4a0f0517d7cafe980374da9d5164eaf"]]},"Account":{"ref":"43900994bd3477e9bb6808a9066e857a2da33363","files":[["native-kmp/iosApp/Features/Account/AccountScreen.swift","fc4616383d8ee69b268c7b64e002d374962ce7f5"]]},"Explore":{"ref":"ff68aeeaab14e739f23786a4121e904e57b66a8a","files":[["native-kmp/iosApp/Features/Explore/ExplorePresentation.swift","5bb327ea1a95c2780b42bd4d9020f5354c315f35"],["native-kmp/feature-explore/qa/apple/visual-pilot/ExploreVisualPilotApp.swift","0355cb858ca627b62c8e6475963f7996638ab371"]]},"Market":{"ref":"76df704b05450ce198032d2d9e8394f684b63fa1","files":[["native-kmp/iosApp/Features/Market/MarketReviewContent.swift","66b8419d2db15a47e66902460d4717d5dffce86c"],["native-kmp/feature-market/qa/ios-review-pilot/MarketReviewPilot.swift","69d410b334e4c15906703fbd112578f8f5089506"]]},"Comms":{"ref":"1f6957ecb3aa7fa6c9814109a97e06956c26406c","files":[["native-kmp/iosApp/Features/Comms/CallPanel.swift","cf8b425d6559a3a288673b27c339373deba96a43"],["native-kmp/feature-comms/qa/ios-preview/ContentView.swift","167f5e22c7fd674de9207ae78b9ef9fa292d8f17"]]}}
def fail(s): raise RuntimeError(s)
def run(argv,cwd,env,timeout=90):
    p=subprocess.run(list(map(str,argv)),cwd=cwd,env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=timeout)
    if p.returncode: fail(f"{argv[0]} exited {p.returncode}\n"+p.stdout.decode(errors="replace")[-3000:])
    return p.stdout
def load_source(a,pin,pair):
    path,want=pair
    if a.snapshot: b=(a.snapshot/pin["ref"]/path).read_bytes()
    else: b=run(["git","show",pin["ref"]+":"+path],a.repo,os.environ)
    got=hashlib.sha1(f"blob {len(b)}\0".encode()+b).hexdigest()
    if got!=want:fail("Source mismatch: "+path)
    return b
# Each tuple is (action, expected text in the subsequent view-tree dump).
STEPS={
 "Welcome":[("", "Abrir demonstração"),("taptext Abrir demonstração","Demonstração aberta")],
 "Account":[("tapid account.submit","id=account.email"),("tapid account.email; type qa@example.invalid; tapid account.password; type FixturePass12; tapid account.submit","Prévia local: nenhum dado foi enviado.")],
 "Explore":[("scroll 175 300 0 -490 0.2 wheel; wait 0.35; "*6+"scroll 175 300 0 -348 0.2 wheel; wait 0.4","id=explore.item.fixture-12"),("tapid explore.item.fixture-12","id=explore.detail.fixture-12"),("tapid explore.seller.open","Perfil de demonstração"),("tapid explore.back.seller","id=explore.detail.fixture-12"),("tapid explore.back.detail","id=explore.item.fixture-12")],
 "Market":[("","id=market.trade.status text=Proposta"),("taptext Próximo estado de teste","id=market.trade.status text=Negociação aceita"),("taptext Próximo estado de teste","id=market.trade.status text=Concluída")],
 "Comms":[("","Simular chamada recebida"),("taptext Gravar áudio","Microfone não autorizado."),("taptext Permitir microfone simulado; taptext Gravar áudio","Gravando (simulação local)."),("taptext Concluir gravação","Áudio preparado, não enviado."),("taptext Descartar áudio; taptext Simular chamada recebida","Chamada recebida"),("taptext Atender","Em chamada"),("taptext Encerrar","Chamada encerrada"),("taptext Fechar","Simular chamada recebida")]
}
def one(name,a,root,exe,version):
    pin=PINS[name]; files=[load_source(a,pin,p) for p in pin["files"]]
    lane=root/name;lane.mkdir();env=dict(os.environ,ISIM_STANDALONE="1",ISIM_DATA=str(lane/"device"))
    run([exe,"new",name,"--org","app.hypou.fixture"],lane,env)
    proj=lane/name; views=proj/name; view=views/"ContentView.swift";app=views/(name+"App.swift")
    pbx=proj/(name+".xcodeproj")/"project.pbxproj"
    if name in ("Welcome","Account"):
        flags="-D "+("HYPOU_CLEANROOM" if name=="Welcome" else "HYPOU_ISIM")
        base=pbx.read_text(); marker="SWIFT_VERSION = 5.0;"
        if not base.count(marker):fail("isim project format changed")
        pbx.write_text(base.replace(marker,marker+' OTHER_SWIFT_FLAGS = "'+flags+'";'))
    if name=="Account":view.write_bytes(files[0]+b'\nstruct ContentView:View { var body:some View { AccountEntryPreview(initialStage:"LOGIN") } }\n')
    elif name=="Comms":view.write_bytes(b"\n".join(files))
    else:view.write_bytes(files[0]);app.write_bytes(files[1])
    (lane/"build.log").write_bytes(run([exe,"build","-project",name+".xcodeproj","-scheme",name,"-configuration","Debug"],proj,env))
    cmds=["wait 0.8"];steps=STEPS[name]
    for i,(action,_) in enumerate(steps):
        if action:cmds.append(action)
        cmds += ["wait 0.45",f"dump views {i}.txt",f"shot {i}.png"]
    cmds.append("quit")
    (lane/"run.log").write_bytes(run([exe,"run",str(proj/"build"/(name+".app")),"--device","iphone17","--os","26","--headless","--script","; ".join(cmds)],lane,env))
    dumps=[];img=[]
    for i,(_,mark) in enumerate(steps):
        d=(lane/f"{i}.txt").read_text()
        if mark not in d:fail(f"{name} step {i}: missing {mark!r}. Inspect {lane}/{i}.txt")
        b=(lane/f"{i}.png").read_bytes()
        if b[:8]!=b"\x89PNG\r\n\x1a\n" or int.from_bytes(b[16:20],"big")!=804 or int.from_bytes(b[20:24],"big")!=1748:fail("unexpected PNG")
        dumps.append(d);img.append(hashlib.sha256(b).hexdigest())
    if name=="Account" and ("nenhum dado foi enviado" in dumps[0] or any("Minha conta" in d for d in dumps)):fail("account positive/negative failed")
    if name=="Explore":
        def offset(d):
            m=re.search(r"_SUIScrollView.*?text=offset (-?[0-9.]+)",d)
            if not m:fail("missing scroll view offset")
            return float(m[1])
        if not(offset(dumps[0])>2000 and abs(offset(dumps[-1])-offset(dumps[0]))<=2):fail("deep scroll position not restored")
    return dict(ref=pin["ref"],asserted_states=len(steps),png_hashes=img)
def main():
    a=argparse.ArgumentParser(description=__doc__)
    g=a.add_mutually_exclusive_group(required=True);g.add_argument("--repo",type=Path,help="existing local Git repository containing pinned commits");g.add_argument("--snapshot",type=Path,help="existing offline source cache arranged as <sha>/<repo path>")
    a.add_argument("--out",type=Path,required=True,help="new or empty output directory (private QA data)")
    a=a.parse_args();root=a.out.resolve();root.mkdir(parents=True,exist_ok=True)
    if any(root.iterdir()):fail("output must be empty")
    exe=shutil.which(os.environ.get("ISIM","isim"))
    if not exe:fail("isim not on PATH")
    version=run([exe,"version"],root,os.environ).decode()
    if not version.startswith("isim 0.36.0\n"):fail("expected pinned isim 0.36.0")
    results={}
    for name in PINS:
        results[name]=one(name,a,root,exe,version);print(name, "PASS",results[name]["asserted_states"],flush=True)
    if set(results)!=set(STEPS):fail("empty/missing lanes")
    (root/"PASS.json").write_text(json.dumps({"scope":"isolated clean-room UI fixtures only; not Apple, not KMP host", "lanes":results},ensure_ascii=False,indent=2)+"\n")
if __name__=="__main__":main()
