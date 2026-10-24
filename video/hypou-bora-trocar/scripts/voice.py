"""Generate narration with OpenAI. API key is read only from the process environment."""
from pathlib import Path
import hashlib,json,os,sys,urllib.request,urllib.error
project=Path(__file__).resolve().parents[1]
root=project.parents[1]
config=json.loads((project/'narration.json').read_text())
out=root/'build/hypou-audio/voice';out.mkdir(parents=True,exist_ok=True)
key=os.environ.get('OPENAI_API_KEY')
if not key: raise SystemExit('OPENAI_API_KEY is required; never add it to this project.')
clips=[]
for clip in config['clips']:
 p=out/f"{clip['id']}.wav"
 if not p.exists():
  payload={k:config[k] for k in ['model','voice','instructions']}
  payload.update(input=clip['text'],response_format='wav',speed=1.04)
  req=urllib.request.Request('https://api.openai.com/v1/audio/speech',data=json.dumps(payload).encode(),headers={'Authorization':'Bearer '+key,'Content-Type':'application/json'})
  try:
   with urllib.request.urlopen(req,timeout=90) as response: data=response.read()
  except urllib.error.HTTPError as e:
   raise SystemExit(f'OpenAI speech request failed: HTTP {e.code}; no credentials logged.')
  p.write_bytes(data)
 clips.append({**clip,'file':p.name,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()})
 print(f"Generated narration: {clip['id']}",flush=True)
(out/'openai-manifest.json').write_text(json.dumps({'provider':'OpenAI','model':config['model'],'voice':config['voice'],'clips':clips},indent=2,ensure_ascii=False))
