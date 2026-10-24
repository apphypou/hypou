"""Edit licensed Mixkit effects to the existing animation; no music bed."""
from pathlib import Path
import argparse
import hashlib
import json
import subprocess
import wave
import numpy as np

SR = 48000
PROJECT = Path(__file__).resolve().parents[1]
ROOT = PROJECT.parents[1]
SOURCES = {r['id']: r for r in json.loads((PROJECT / 'sfx-sources.json').read_text())}

# Time denotes the audible accent/peak, aligned to the corresponding visual beat.
# id, peak time, level dB, speed, pan, visual action
CUES = [
 ('3005',.10,-22,1.1,0,'entrada do título'),
 ('1491',.8,-24,1.3,-.2,'celular entra'),
 ('2357',1.10,-23,1.1,.2,'selo Bora descobrir'),
 ('1490',3.00,-18,1.6,0,'transição Explorar'),
 ('3005',3.45,-24,1.1,0,'instrução deslize'),
 ('1491',4.40,-18,1.1,-.3,'deslize iate para casa'),
 ('2580',6.00,-20,1,0,'toque no filtro'),
 ('1491',6.15,-26,1.5,.1,'painel de filtros abre'),
 ('2580',7.1667,-19,1.1,0,'seleção Imóveis'),
 ('1490',8.00,-19,1.6,0,'transição Propostas'),
 ('2356',8.67,-23,1.1,0,'MacBook e iPhone'),
 ('2580',11.80,-19,1.1,0,'toque no Chat'),
 ('1490',12.00,-20,1.6,0,'abre conversa da mesma proposta'),
 ('2354',12.78,-25,1,0,'entrada da conversa'),
 ('2580',14.6667,-22,1.1,0,'toque para enviar mensagem local'),
 ('2357',14.8,-23,1.1,.1,'mensagem aparece na conversa'),
 ('1490',19.00,-18,1.5,0,'encerramento'),
 ('3005',19.46,-23,1,0,'logo Hypou'),
 ('951',20.05,-26,1,0,'assinatura final'),
]

def short_time(t):
    if 3 <= t < 5.8:
        return (t - 3) / 2
    if 181/30 <= t < 233/30:
        return 1.4 + (t - 181/30) / 2
    if 280/30 <= t < 355.6/30:
        return 68/30 + (t - 280/30) / 2.7
    if 19 <= t < 24:
        return 3.2 + (t - 19) * 144/149
    return None


def sample(sound_id, speed):
    meta = SOURCES[sound_id]
    path = ROOT / meta['file']
    if not path.is_file():
        raise FileNotFoundError(f'{path}: execute scripts/fetch-sfx.py primeiro')
    if hashlib.sha256(path.read_bytes()).hexdigest() != meta['sha256']:
        raise ValueError(f'Source checksum mismatch: {path}')
    data = subprocess.check_output([
        'ffmpeg', '-v', 'error', '-i', str(path), '-ac', '2', '-ar', str(SR),
        '-af', 'highpass=f=45,lowpass=f=14000', '-f', 'f32le', '-',
    ])
    x = np.frombuffer(data, dtype=np.float32).reshape(-1, 2).astype(np.float64)
    amplitude = np.max(np.abs(x), axis=1)
    threshold = max(.002, float(amplitude.max()) * .005)
    active = np.where(amplitude > threshold)[0]
    x = x[max(0, active[0] - int(.012 * SR)):min(len(x), active[-1] + int(.075 * SR))]
    positions = np.arange(0, len(x) - 1, speed)
    x = np.column_stack([np.interp(positions, np.arange(len(x)), x[:, ch]) for ch in [0, 1]])
    x /= max(np.max(np.abs(x)), 1e-8)
    edge = min(int(.003 * SR), len(x) // 4)
    x[:edge] *= np.linspace(0, 1, edge)[:, None]
    tail = min(int(.035 * SR), len(x) // 4)
    x[-tail:] *= np.linspace(1, 0, tail)[:, None]
    # A 4ms energy window finds the perceived accent rather than a single click.
    energy = np.mean(x*x, axis=1)
    kernel = np.ones(int(.004 * SR)) / int(.004 * SR)
    peak = int(np.argmax(np.convolve(energy, kernel, mode='same'))) / SR
    return x, peak


def mix(seconds, output):
    audio = np.zeros((seconds * SR, 2))
    trace = []
    for sound_id, at, db, speed, pan, action in CUES:
        if seconds == 8:
            at = short_time(at)
            if at is None:
                continue
            if at < 5:
                speed *= 1.12
        clip, accent = sample(sound_id, speed)
        clip *= 10 ** (db / 20)
        clip *= np.array([1 - max(0, pan) * .6, 1 + min(0, pan) * .6])
        start = round((at - accent) * SR)
        if start < 0:
            clip = clip[-start:]
            start = 0
        end = min(len(audio), start + len(clip))
        audio[start:end] += clip[:end-start]
        trace.append({'provider': 'Mixkit', 'source_id': sound_id, 'name': SOURCES[sound_id]['name'], 'peak_time': round(at, 4), 'start': round(start/SR, 4), 'speed': round(speed, 4), 'level_db': db, 'visual_action': action})
    # Fixed gain retains the intentional breathing room between actions.
    audio *= 1.25
    # Narration is decoded separately and fitted only when a phrase exceeds its slot.
    voice_dir = ROOT / 'build/hypou-audio/voice'
    voice_meta = json.loads((voice_dir/'openai-manifest.json').read_text())
    voice_trace = []
    for row in voice_meta['clips']:
        if (seconds == 8) != (row['id'] == 'short'): continue
        raw = subprocess.check_output(['ffmpeg','-v','error','-i',str(voice_dir/row['file']),'-ac','1','-ar',str(SR),'-f','f32le','-'])
        voice = np.frombuffer(raw,dtype=np.float32).copy()
        active = np.where(np.abs(voice) > .005)[0]
        voice = voice[max(0,active[0]-int(.03*SR)):min(len(voice),active[-1]+int(.05*SR))]
        speed = max(1, len(voice)/SR/row['max'])
        if speed > 1:
            voice = np.frombuffer(subprocess.run(['ffmpeg','-v','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-af',f'atempo={speed}','-f','f32le','-'],input=voice.tobytes(),stdout=subprocess.PIPE,check=True).stdout,dtype=np.float32).copy()
        voice *= .19 / max(float(np.sqrt(np.mean(voice**2))), 1e-8)
        voice *= min(1,.76/max(float(np.max(np.abs(voice))),1e-8))
        start = round(row['at']*SR); end = min(len(audio),start+len(voice))
        audio[start:end] *= .38
        audio[start:end] += voice[:end-start,None]
        voice_trace.append({'id':row['id'],'start':row['at'],'end':end/SR,'tempo':speed,'text':row['text']})
    # Leave enough headroom for a stereo-to-mono sum and AAC overshoot.
    audio *= min(1,.60/max(float(np.max(np.abs(audio))),1e-8))
    (output/f'voice-cues-{seconds}s.json').write_text(json.dumps(voice_trace,indent=2,ensure_ascii=False))
    fade = int(.06 * SR)
    audio[-fade:] *= np.linspace(1, 0, fade)[:, None]
    output.mkdir(parents=True, exist_ok=True)
    with wave.open(str(output / f'interactive-mix-{seconds}s.wav'), 'wb') as wav:
        wav.setnchannels(2)
        wav.setsampwidth(2)
        wav.setframerate(SR)
        wav.writeframes((audio * 32767).astype('<i2').tobytes())
    (output / f'interactive-sfx-{seconds}s.json').write_text(json.dumps(trace, indent=2, ensure_ascii=False))
    print(f'{seconds}s: {len(trace)} licensed effects, individually aligned; OpenAI voice mixed with ducked effects')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    mix(24, args.output)
    mix(8, args.output)
