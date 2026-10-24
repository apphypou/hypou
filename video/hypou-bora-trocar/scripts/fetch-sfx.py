"""Download the licensed inputs into a local build cache, never a public bundle."""
from pathlib import Path
import hashlib
import json
import urllib.request

project = Path(__file__).resolve().parents[1]
root = project.parents[1]
for source in json.loads((project / 'sfx-sources.json').read_text()):
    path = root / source['file']
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.exists():
        urllib.request.urlretrieve(source['download'], path)
    if hashlib.sha256(path.read_bytes()).hexdigest() != source['sha256']:
        raise ValueError(f'Arquivo diferente da fonte registrada: {path}')
    print(f"Pronto: {source['name']}")
