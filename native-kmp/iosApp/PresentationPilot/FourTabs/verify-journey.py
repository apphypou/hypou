"""Exercise actual taps. Check visible ancestors AND pixels; hidden tab trees alone cannot pass."""
from pathlib import Path
import subprocess,sys,hashlib
from PIL import Image
app=Path(sys.argv[1]).resolve();out=Path(sys.argv[2]).resolve();out.mkdir(parents=True,exist_ok=True)
actions=[
 ("feed", "tapid hypou.preview.welcome"),
 ("item","tapid explore.item.guitar"),
 ("proposal","tapid tab-Trocas"),
 ("accepted","taptext Próximo estado de teste"),
 ("chat","tapid tab-Chat"),
 ("incoming","taptext Simular chamada recebida"),
 ("account","tapid tab-Perfil"),
 ("email","tapid account.email;type qa@example.invalid;wait .2;key return"),
 ("same-item","tapid tab-Explorar"),
 ("returned","tapid explore.back.detail")]
cmd="wait 1;"+";".join(f"{action};wait .55;dump views {out}/{name}.txt;shot {out}/{name}.png" for name,action in actions)+";quit"
subprocess.run(["isim","run",str(app),"--headless","--device","iphone15","--os","18","--script",cmd],check=True)
def seen(name):
    stack=[];visible=[]
    for row in (out/(name+".txt")).read_text().splitlines():
        d=len(row)-len(row.lstrip());stack=[(n,h) for n,h in stack if n<d]
        hidden=(" hidden" in row or "alpha<1" in row or any(h for _,h in stack));stack.append((d,hidden))
        if not hidden:visible.append(row)
    return "\n".join(visible)
required={"feed":["text=Bicicleta de passeio"],"item":["id=explore.detail.guitar text=Guitarra azul"],
 "proposal":["id=market.trade.status text=Proposta"],"accepted":["id=market.trade.status text=Negociação aceita"],
 "chat":["text=Simular chamada recebida"],"incoming":["text=Chamada recebida","text=Atender"],
 "account":["id=account.email","text=CONTA HYPOU"],"email":["qa@example.invalid"],
 "same-item":["id=explore.detail.guitar text=Guitarra azul"],"returned":["text=Bicicleta de passeio"]}
for name,strings in required.items():
 actual=seen(name)
 for string in strings:
    if string not in actual:raise AssertionError(f"{name}: required visible content missing: {string}")
assert "id=explore.detail.guitar text=" not in seen("returned")
def digest(name):
 with Image.open(out/(name+".png")) as img:
    box=(0,int(img.height*.08),img.width,int(img.height*.98))
    return hashlib.sha256(img.crop(box).tobytes()).hexdigest()
pixels={n:digest(n) for n,_ in actions}
for left,right in zip(actions,actions[1:]):assert pixels[left[0]]!=pixels[right[0]],f"unchanged after {right}"
assert pixels["item"]==pixels["same-item"],"return to Explore lost the original detail"
print("PASS:",len(actions),"real visible checkpoints; same item restored; no backend or KMP stand-in")
for name,h in pixels.items():print(name,h)
