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
cases.update({
    "PROFILE":[
        ("home","wait 0.1",False,["account.profile.name","Cidade de teste","Bio de demonstração","account.logout"]),
        ("logout_asked","tapid account.logout",False,["Sair da conta?","Continuar na conta","!saída não executada"]),
        ("logout_cancelled","tapid alert-Continuar na conta",False,["account.profile.name","!id=isim-alert","!saída não executada"]),
        ("logout_confirmed","tapid account.logout; wait 0.25; tapid alert-Sair",False,["saída não executada."]),
        ("delete_requested","tapid account.delete.request",False,["exclusão da conta é permanente","account.delete.consent","!exclusão não solicitada."]),
        ("without_consent","tapid account.submit",False,["account.delete.consent","!exclusão não solicitada."]),
        ("with_consent","tapid account.delete.consent; tapid account.submit",False,["exclusão não solicitada."]),
    ],
    "DELETE_APPLE":[
        ("blocked","tapid account.delete.consent; tapid account.submit",False,["confirmação da Apple","!exclusão não solicitada."]),
    ],
    "EDIT_PROFILE":[
        ("native_fields","wait 0.1",False,["account.profile.editName","account.profile.location","account.profile.bio"]),
        ("save_fixture","tapid account.submit",False,["o perfil não foi salvo."]),
    ],
    "SETTINGS":[
        ("reminder_label","wait 0.1",False,["id=account.settings.reminder text=off","Não ativa notificações do sistema."]),
        ("reminder_tap","tapid account.settings.reminder",False,["id=account.settings.reminder text=on","Sem leitura de preferências reais."]),
    ],
})
cases.update({
    "INTERESTS":[
        ("empty","tapid account.submit",False,["0 categorias selecionadas","!nenhuma preferência foi salva."]),
        ("choose","tapid account.interests.all; tapid account.submit",False,["3 categorias selecionadas","nenhuma preferência foi salva."]),
        ("clear","tapid account.interests.all",False,["0 categorias selecionadas","Selecionar todas"]),
    ],
    "WELCOME":[
        ("explore","tapid account.finish.explore",False,["Tudo pronto!","Destino de teste: Explorar."]),
        ("new_item","tapid account.finish.create",False,["Destino de teste: novo item."]),
    ],
    "RESEND_ACK":[
        ("ready","wait 0.15",False,["Reenviar código","!confirmação recebida"]),
        ("confirmed","tapid account.resend",False,["Reenviar em","confirmação recebida."]),
    ],
    "RESEND_OFFLINE":[
        ("retry_available","tapid account.resend",False,["Reenviar código","Serviço indisponível.","!Reenviar em"]),
    ],
    "PROFILE_RETRY":[
        ("failed_read","wait 0.1",False,["Não foi possível carregar o perfil.","Tentar novamente","!Pessoa de teste"]),
        ("retry","tapid account.submit",False,["nenhuma conta foi aberta.","!Pessoa de teste"]),
    ],
})
cases["PROFILE"].insert(1,("wishes","tapid account.wishes",False,["Destino de teste: Meus desejos."]))
stages=os.environ.get("HYPOU_IOS_STAGES","").split(",") if os.environ.get("HYPOU_IOS_STAGES") else list(cases)
if any(stage not in cases for stage in stages): raise ValueError("Unknown requested stage")
print("Fixture evidence:",out,flush=True)
for stage in stages:
    states=cases[stage]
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
        assert len(dump)>50 and (notice in dump)==want_notice,(stage,name,"expected native form state",want_notice)
        assert all((label[1:] not in dump if label.startswith("!") else label in dump) for label in labels),(stage,name,"missing label")
        assert "Minha conta" not in dump,(stage,name,"unexpected signed-in state")
        print("PASS",stage,name,flush=True)
print("Verified",sum(len(cases[stage]) for stage in stages),"offline SwiftUI states across",len(stages),"screens")
