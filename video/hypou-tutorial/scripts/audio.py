"""New tutorial edit: natural-speed Realtime narration and restrained licensed clicks."""
from pathlib import Path
import json,subprocess,wave,hashlib
import numpy as np
P=Path(__file__).resolve().parents[1];R=P.parents[1];O=R/'output/hypou-tutorial';V=R/'build/hypou-tutorial/voice';SR=48000;D=48
O.mkdir(parents=True,exist_ok=True)
m=json.loads((V/'manifest.json').read_text());mix=np.zeros((SR*D,2));cues=[]
for c in m['clips']:
 raw=subprocess.check_output(['ffmpeg','-v','error','-i',str(V/c['file']),'-ar',str(SR),'-ac','1','-f','f32le','-'])
 x=np.frombuffer(raw,np.float32).copy();nz=np.where(abs(x)>.004)[0];x=x[max(0,nz[0]-960):min(len(x),nz[-1]+2400)]
 x*=min(.15/max(np.sqrt(np.mean(x*x)),1e-8),.56/max(abs(x).max(),1e-8))
 start=round(c['at']*SR);end=start+len(x);assert end<SR*D
 mix[start:end]+=x[:,None]
 cues.append({'id':c['id'],'start':c['at'],'end':end/SR,'text':c['text'].replace('ráipou','HYPOU'),'tempo':1})
# Source WAVs remain ignored build artifacts; distribution is the incorporated video only.
sources=json.loads((P/'public/sfx-sources.json').read_text());mapping={x['id']:x for x in sources}
for sid,t,gain in [('3005',.15,.035),('2580',9.35,.06),('2580',13.15,.05),('2580',21.15,.05),('2357',21.6,.04),('2580',27.7,.045),('2580',33.5,.035),('951',44.15,.035)]:
 meta=mapping[sid];src=R/meta['file'];assert hashlib.sha256(src.read_bytes()).hexdigest()==meta['sha256']
 raw=subprocess.check_output(['ffmpeg','-v','error','-i',str(src),'-ar',str(SR),'-ac','2','-f','f32le','-']);x=np.frombuffer(raw,np.float32).reshape(-1,2).copy();nz=np.where(np.max(abs(x),axis=1)>.003)[0];x=x[nz[0]:min(len(x),nz[-1]+2400)];x*=gain/max(abs(x).max(),1e-8);start=round(t*SR);end=min(len(mix),start+len(x));mix[start:end]+=x[:end-start]
mix*=min(1,.60/abs(mix).max())
with wave.open(str(O/'tutorial-mix.wav'),'wb') as w:w.setnchannels(2);w.setsampwidth(2);w.setframerate(SR);w.writeframes((mix*32767).astype('<i2').tobytes())
(O/'voice-cues.json').write_text(json.dumps(cues,ensure_ascii=False,indent=2))
# Sentence-sized captions; punctuation pauses leave breathing room.
segments=[]
import re
for c in cues:
 chunks=re.findall(r'[^.!?]+[.!?]?',c['text']);chunks=[s.strip() for s in chunks if s.strip()];total=sum(len(s) for s in chunks);at=c['start']
 for s in chunks:
  end=at+(c['end']-c['start'])*len(s)/total;segments.append({'start':round(at,3),'end':round(end,3),'text':s});at=end
(P/'src/captions.json').write_text(json.dumps(segments,ensure_ascii=False,indent=2))
def tc(t):
 ms=round(t*1000);return f'{ms//3600000:02}:{ms//60000%60:02}:{ms//1000%60:02},{ms%1000:03}'
(O/'hypou-tutorial.srt').write_text('\n\n'.join(f"{i+1}\n{tc(s['start'])} --> {tc(s['end'])}\n{s['text']}" for i,s in enumerate(segments))+'\n')
print('Narration at original speed; all eight clips mixed; captions exported.')
