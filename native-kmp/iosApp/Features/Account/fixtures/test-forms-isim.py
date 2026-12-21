#!/usr/bin/env python3
"""Exercise only the real local SwiftUI fields in the fixture, no authentication or network."""
import os
from pathlib import Path
import subprocess
import tempfile

driver = Path(__file__).with_name("preview-isim.sh")
out = Path(tempfile.mkdtemp(prefix="hypou-account-ios-"))
isim = os.environ.get("ISIM","isim")
env = dict(os.environ, ISIM_DATA=str(out/"data"), ISIM_STANDALONE="1", RUN_TESTS="0", RUN_PREVIEW="0")
notice = "Prévia local: nenhum dado foi enviado."
cases = {
    "LOGIN": [
        ("empty","tapid account.submit",False,["account.email","account.password"]),
        ("ready","tapid account.email; type qa@example.invalid; tapid account.password; type FixturePass12; tapid account.submit",True,[]),
    ],
    "REGISTER": [
        ("empty","tapid account.submit",False,["account.terms","account.confirm"]),
        ("mismatch","tapid account.email; type qa@example.invalid; tapid account.password; type FixturePass12; tapid account.confirm; type FixturePass1; tapid account.submit",False,["As senhas não coincidem."]),
        ("no_terms","tapid account.confirm; type 2; tapid account.submit",False,[]),
        ("accepted","tapid account.terms; tapid account.submit",True,[]),
    ],
    "RECOVER": [
        ("empty","tapid account.submit",False,["Enviar código"]),
        ("address","tapid account.email; type qa@example.invalid; tapid account.submit",True,[]),
    ],
    "SIGNUP_CODE": [
        ("empty","tapid account.submit",False,["account.code"]),
        ("five","tapid account.code; type 01234; tapid account.submit",False,["Digite os seis números do código."]),
        ("six","tapid account.code; type 5; tapid account.submit",True,[]),
    ],
    "RECOVERY_CODE": [
        ("empty","tapid account.submit",False,["account.code"]),
        ("five","tapid account.code; type 01234; tapid account.submit",False,["Digite os seis números do código."]),
        ("six","tapid account.code; type 5; tapid account.submit",True,[]),
    ],
    "RESET_PASSWORD": [
        ("empty","tapid account.submit",False,["Salvar nova senha"]),
        ("mismatch","tapid account.password; type FixturePass12; tapid account.confirm; type FixturePass1; tapid account.submit",False,["As senhas não coincidem."]),
        ("match","tapid account.confirm; type 2; tapid account.submit",True,[]),
    ],
}
print("Fixture evidence:",out,flush=True)
for stage,states in cases.items():
    built = subprocess.run(["bash",str(driver),stage],env=env,capture_output=True,text=True,check=True,timeout=90)
    (out/(stage+".build.log")).write_text(built.stdout+built.stderr)
    app = next(line.removeprefix("Fixture built at: ") for line in built.stdout.splitlines() if line.startswith("Fixture built at: "))
    cmds=["wait 0.7"]
    for name,actions,_,_ in states:
        cmds.extend([actions,"wait 0.25","dump views "+str(out/(stage+"-"+name+".txt"))])
    cmds.extend(["shot "+str(out/(stage+".png")),"quit"])
    run=subprocess.run([isim,"run",app,"--device","iphone15","--headless","--script","; ".join(cmds)],env=env,capture_output=True,text=True,timeout=45)
    (out/(stage+".run.log")).write_text(run.stdout+run.stderr)
    run.check_returncode()
    for name,_,want_notice,labels in states:
        dump=(out/(stage+"-"+name+".txt")).read_text()
        assert "account.submit" in dump and (notice in dump)==want_notice,(stage,name,"expected native form state",want_notice)
        assert all(label in dump for label in labels),(stage,name,"missing label")
        assert "Minha conta" not in dump,(stage,name,"unexpected signed-in state")
        print("PASS",stage,name,flush=True)
print("Verified",sum(map(len,cases.values())),"offline SwiftUI states across",len(cases),"screens")
