"""Original deterministic 20s electronic score; no samples. Requires numpy."""
from pathlib import Path
import wave
import numpy as np
SR=48000
rng=np.random.default_rng(260926)
mix=np.zeros((SR*20,2))
def add(x,at,gain=1,pan=0):
 i=round(at*SR); n=min(len(x),len(mix)-i)
 if n<=0:return
 mix[i:i+n,0]+=x[:n]*gain*np.sqrt((1-pan)/2)
 mix[i:i+n,1]+=x[:n]*gain*np.sqrt((1+pan)/2)
def time(d):return np.arange(round(d*SR))/SR
def hz(n):return 440*2**((n-69)/12)
def pluck(n,d=.8):
 t=time(d); h=hz(n)
 return (1-np.exp(-t*650))*(np.sin(2*np.pi*h*t)*np.exp(-t*5)+.32*np.sin(2*np.pi*h*2*t)*np.exp(-t*12)+.1*np.sin(2*np.pi*h*3*t)*np.exp(-t*18))
def pad(notes,at,d,gain):
 t=time(d); x=np.zeros(len(t))
 for n in notes:
  h=hz(n); x+=(np.sin(2*np.pi*h*t)+.18*np.sin(2*np.pi*h*2*t+.2)+.22*np.sin(2*np.pi*h*1.002*t))/len(notes)
 x*=np.minimum(t/.22,1)*np.minimum((d-t)/.9,1)
 add(x,at,gain,-.23);add(x,at+.023,gain*.75,.25)
def kick(at,g=.65):
 t=time(.4);phase=np.cumsum(48+92*np.exp(-t*32))/SR
 x=np.sin(2*np.pi*phase)*np.exp(-t*13)*(1-np.exp(-t*1600))+rng.normal(0,1,len(t))*.08*np.exp(-t*170)
 add(x,at,g)
def hat(at,g=.035,pan=.2):
 t=time(.085);n=rng.normal(0,1,len(t));n-=np.roll(n,1)
 add(n*np.exp(-t*65)*(1-np.exp(-t*3000)),at,g,pan)
def snap(at,g=.12):
 t=time(.16);n=np.convolve(rng.normal(0,1,len(t)),[.1,.25,.3,.25,.1],'same')
 x=n*(np.exp(-t*34)+.38*np.exp(-np.maximum(t-.021,0)*70)*(t>.021))+.08*np.sin(2*np.pi*178*t)*np.exp(-t*45)
 add(x,at,g,-.12)
def swish(at,d=.35,g=.11,direction=1):
 t=time(d);n=np.convolve(rng.normal(0,1,len(t)),np.ones(12)/12,'same');env=np.sin(np.pi*t/d)**2
 chirp=np.sin(2*np.pi*(170*t+900*t*t))*np.exp(-t*6)*.045
 add(n*env+chirp,at,g,-direction*.65);add(n*env,at+.022,g*.7,direction*.65)
# D minor 9 / B-flat major 7 / F major 9. Sparse, warm harmonic bed.
for notes,at,d,g in [([50,57,60,64,69],0,4.3,.29),([46,53,57,60,65],4,3.4,.24),([50,57,60,64,69],7,4.3,.22),([53,57,60,64,67],11,5.4,.29),([50,57,60,64,69],16,4,.31)]:pad(notes,at,d,g)
for beat in range(36):
 at=beat*.5
 if at<3:
  if beat in (0,3):kick(at,.48)
  continue
 if 10.5<=at<11:continue
 if beat%4 in (0,3):kick(at,.60 if at<16 else .45)
 if beat%4 in (1,3):snap(at,.14)
 if 3<=at<16:
  hat(at+.25,.032,(-1 if beat%2 else 1)*.35)
  if beat%4==2:hat(at+.375,.021,-.4)
 root=38 if at<7 else 34 if at<11 else 41 if at<16 else 38
 if beat%2==0:
  t=time(.36);h=hz(root);x=np.sin(2*np.pi*h*t)+.33*np.sin(2*np.pi*h*2*t)+.14*np.sin(2*np.pi*h*3*t)
  add(x*np.minimum(t/.012,1)*np.exp(-t*8),at+.016,.23)
for at,n in [(3.5,69),(4.25,72),(4.75,76),(5.5,74),(6.25,69),(7.5,65),(8.5,69),(9.5,72),(11,69),(11.25,72),(11.5,76),(12.5,77),(13.25,76),(14,72),(14.75,69),(16,74),(16.5,69),(17,62)]:
 x=pluck(n,1.45);add(x,at,.16 if at<11 else .19,-.3 if n%2 else .3);add(x,at+.1875,.038,.5);add(x,at+.375,.018,-.5)
# Cues at camera entrance, screen swap, positive swipe, offer, select, submit, match, resolve.
for at,d,g,direction in [(0,.43,.14,1),(2.74,.47,.21,-1),(3.4,.35,.12,-1),(5.8,.55,.25,1),(6.5,.42,.16,1),(10.91,.34,.15,1),(16,.4,.18,-1)]:swish(at,d,g,direction)
for at,n in [(7.83,81),(9.47,69),(11.03,86)]:
 x=pluck(n,.28);add(x,at,.23);add(x,at+.085,.032,.4)
for at,notes in [(11.08,[74,81,86]),(16.45,[62,69,74])]:
 for j,n in enumerate(notes):
  x=pluck(n,2);add(x,at+j*.075,.10,-.2+j*.2)
  for delay,g in [(.13,.024),(.29,.013),(.47,.008)]:add(x,at+j*.075+delay,g,(-1 if j%2 else 1)*.5)
mix=np.tanh(mix*.9)
fade=np.minimum(np.arange(len(mix))/(SR*.005),1)*np.minimum((len(mix)-1-np.arange(len(mix)))/(SR*.38),1)
mix*=fade[:,None];mix*=.86/max(np.max(np.abs(mix)),1e-9)
output=Path(__file__).resolve().parents[1]/'public'/'score-raw.wav'
with wave.open(str(output),'wb') as w:
 w.setnchannels(2);w.setsampwidth(2);w.setframerate(SR);w.writeframes((mix*32767).astype('<i2').tobytes())
print(output)
