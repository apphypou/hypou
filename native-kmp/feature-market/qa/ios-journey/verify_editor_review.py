#!/usr/bin/env python3
"""From this checkout, run with an installed open-source isim and an empty output directory. No network or Apple SDK."""
from pathlib import Path
import argparse, os, shutil, subprocess
args=argparse.ArgumentParser(description=__doc__)
args.add_argument("--isim",type=Path,required=True);args.add_argument("--out",type=Path,required=True);a=args.parse_args()
exe=str(a.isim.resolve());out=a.out.resolve();out.mkdir(parents=True,exist_ok=False)
here=Path(__file__).resolve().parent;root=next(p for p in here.parents if (p/"native-ios").is_dir())
sources=root/"native-ios/Features/Market/Sources/HypouMarket";ui=root/"native-kmp/iosApp/Features/Market"
env=dict(os.environ,ISIM_STANDALONE="1",ISIM_DATA=str(out/"simulated-device"))
def run(argv,cwd,log):
    with (out/log).open("wb") as f: subprocess.run(argv,cwd=cwd,env=env,stdout=f,stderr=subprocess.STDOUT,check=True,timeout=180)
run([exe,"new","PhotoJourney","--org","app.hypou.fixture"],out,"new.log")
project=out/"PhotoJourney";app=project/"PhotoJourney"
shutil.copyfile(sources/"Market.swift",app/"ContentView.swift")
for name in ("MarketPhotoBatch.swift","MarketPhotoPicker.swift","MarketViews.swift"):shutil.copy2(sources/name,app/name)
shutil.copy2(ui/"MarketProposalReview.swift",app/"MarketProposalReview.swift")
shutil.copyfile(here/"MarketEditorProposalPilot.swift",app/"PhotoJourneyApp.swift")
pbx=project/"PhotoJourney.xcodeproj/project.pbxproj";st=pbx.read_text();assert "SWIFT_VERSION = 5.0;" in st
pbx.write_text(st.replace("SWIFT_VERSION = 5.0;",'SWIFT_VERSION = 5.0; OTHER_SWIFT_FLAGS = "-D HYPOU_ISIM";'))
run([exe,"build","-project","PhotoJourney.xcodeproj","-scheme","PhotoJourney","-configuration","Debug"],project,"build.log")
id="market.listing.edit.aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
def lane(name,cmd):
    run([exe,"run",str(project/"build/PhotoJourney.app"),"--device","iphone17","--os","26","--headless","--script","wait 1; "+cmd+"; quit"],out,name+".log")
def check(name,needle):
    if needle not in (out/(name+".txt")).read_text():raise SystemExit(name+": missing "+needle)
lane("editor","tapid qa.market.editor.open; wait 0.5; tapid market.listing.create; wait 0.5; dump views create.txt; shot create.png; tapid market.listing.close; wait 0.5; tapid "+id+"; wait 0.5; dump views edit.txt; shot edit.png")
check("create",'id=market.listing.name text=""');check("edit",'id=market.listing.price text="40,00"');check("edit","Foto já publicada")
lane("edit-save","tapid qa.market.editor.open; wait 0.45; tapid "+id+"; wait 0.45; tapid market.listing.name; type Revisado; wait 0.3; tapid market.listing.consent; wait 0.3; tapid market.listing.submit; wait 0.5; dump views edit-saved.txt; shot edit-saved.png; tapid market.listing.close; wait 0.5; dump views list-saved.txt; tapid "+id+"; wait 0.5; dump views edit-reopened.txt")
check("edit-saved","Anúncio enviado para análise.");check("edit-reopened",'id=market.listing.name text="Jogo de testeRevisado"')
assert (out/"list-saved.txt").read_text().count("id="+id)==1,"edited listing duplicated"
lane("proposal","tapid qa.market.offer.open; wait 0.5; dump views reviewed.txt; shot reviewed.png; tapid market.proposal.send; wait 0.5; dump views sent.txt; shot sent.png")
check("reviewed","id=market.review.total text=Total: R$ 100,00");check("reviewed","id=qa.market.writes text=Envios confirmados: 0");check("sent","id=market.review.sent");check("sent","id=qa.market.writes text=Envios confirmados: 1")
assert "id=market.proposal.send" not in (out/"sent.txt").read_text(),"still actionable after receipt"
print("PASS: create/edit SwiftUI, saved/reopened single listing, review 0 -> explicit receipt 1 (offline fixture).")

lane("owned-listing","tapid qa.market.editor.open; wait 0.5; tapid market.listing.remove.aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee; wait 0.5; dump views remove-review.txt; shot remove-review.png; tapid market.listing.remove.cancel; wait 0.5; dump views kept.txt; tapid market.listing.remove.aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee; wait 0.5; tapid market.listing.remove.confirm; wait 0.6; dump views gone.txt; shot gone.png")
check("remove-review","id=market.listing.remove.warning")
check("kept","id="+id);check("gone","id=market.listing.removal.status text=Anúncio removido.")
assert ("id="+id) not in (out/"gone.txt").read_text(),"removed fixture still visible"
print("PASS: explicit cancellation preserves listing; confirmed fixture removal hides only chosen listing.")
