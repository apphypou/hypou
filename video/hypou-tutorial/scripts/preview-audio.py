from pathlib import Path
import json,subprocess,wave
import numpy as np
P=Path(__file__).resolve().parents[1];R=P.parents[1];V=R/'build/hypou-clean-preview/voice';O=P/'public/clean-preview';O.mkdir(parents=True,exist_ok=True);SR=48000
m=json.loads((V/'manifest.json').read_text());c=m['clips'][0]
def decode(path,ch):return np.frombuffer(subprocess.check_output(['ffmpeg','-v','error','-i',str(path),'-ar',str(SR),'-ac',str(ch),'-f','f32le','-']),np.float32).reshape(-1,ch).copy()
x=decode(V/c['file'],1);active=np.where(abs(x[:,0])>.004)[0];x=x[max(0,active[0]-1440):min(len(x),active[-1]+2400)];x*=min(.14/max(np.sqrt(np.mean(x*x)),1e-8),.55/max(abs(x).max(),1e-8))
y=np.zeros((10*SR,2));at=round(.45*SR);assert at+len(x)<len(y);y[at:at+len(x)]+=x
# Only discreet, licensed accents; no musical bed or constant whooshing.
for name,t,gain in [('2580',3.22,.04),('2580',5.55,.035),('2580',7.85,.035),('2357',8.45,.028)]:
 a=decode(R/f'build/hypou-audio/mixkit/{name}.wav',2);nz=np.where(np.max(abs(a),axis=1)>.004)[0];a=a[nz[0]:nz[-1]+2400];a*=gain/max(abs(a).max(),1e-8);s=round(t*SR);e=min(len(y),s+len(a));y[s:e]+=a[:e-s]
y*=min(1,.6/abs(y).max())
with wave.open(str(O/'mix.wav'),'wb') as w:w.setnchannels(2);w.setsampwidth(2);w.setframerate(SR);w.writeframes((y*32767).astype('<i2').tobytes())
(O/'voice-timing.json').write_text(json.dumps({'model':m['model'],'voice':m['voice'],'start':.45,'end':.45+len(x)/SR,'text':c['text'],'speed':1},ensure_ascii=False,indent=2))
print('10 seconds; female-directed Marin narration; natural speed; soft clicks.')
