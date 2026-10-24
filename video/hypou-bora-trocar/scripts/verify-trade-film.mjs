import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {cameraAt, story} from '../src/TradeTimeline.ts';
import {nativeTime, referenceTitles, referenceTiming} from '../src/ReferenceTimeline.ts';

assert.match(story[0].first, /Troque/);
assert.equal(story.find(s => s.at === 10.6).second, 'Aguarde o aceite.');
assert.equal(story.find(s => s.at === 12.2).first, 'Após o aceite,');
for (let frame = 0; frame < 600; frame++) {
  const a = cameraAt(frame / 30), b = cameraAt((frame + 1) / 30);
  for (const key of ['top', 'view', 'y', 'height', 'tilt']) assert(Number.isFinite(a[key]));
  assert(Math.abs(a.y - b.y) < 23, `A janela não pode reaparecer em ${frame}`);
  assert(Math.abs(a.height - b.height) < 40, `A câmera deve ter continuidade em ${frame}`);
  assert(a.view >= 1160 && a.view <= 1320);
  assert(a.height > 0 && a.y + a.height < 1800);
}
console.log('Opening explains trade, waiting precedes acceptance, persistent viewport has no frame-to-frame resets (600 frames).');

for (let frame = 0; frame < referenceTiming.duration * 30; frame++) {
  const t = nativeTime(frame / 30);
  assert(Number.isFinite(t) && t >= 0 && t <= 16);
  assert(t <= nativeTime((frame + 1) / 30), `O app não pode voltar de estado em ${frame}`);
}
assert(nativeTime(12) >= 10.65 && nativeTime(14.1) < 12.2, 'Aguardar antes do aceite');
assert(nativeTime(14.3) >= 12.2 && nativeTime(15) < 14, 'Aceite antes do chat');
assert(nativeTime(19) >= 15.95, 'Mensagem enviada no encerramento');
for (const title of referenceTitles) assert(title.end - title.at >= 2.3, 'Tempo mínimo para ler a frase');
assert.equal(nativeTime(-1), 0);
assert.equal(nativeTime(31), 16);
console.log('Reference film: 720 frames keep native state and gestures in order, with readable title holds.');

const asset = name => JSON.parse(readFileSync(new URL(`../public/assets/reference-film/${name}.json`, import.meta.url), 'utf8'));
const capture = asset('native-capture'), narration = asset('narration');
assert.equal(Math.round((referenceTiming.nativeEnd - referenceTiming.nativeStart) * 30), capture.frames, 'O trecho nativo deve preencher sua sequência');
assert(capture.segments.every(s => s.speed === 1), 'Preservar a velocidade das animações nativas');
const bounds = [{at: 0, end: 1.45}, ...referenceTitles, {at: referenceTiming.outro, end: referenceTiming.duration}];
for (const [i, clip] of narration.clips.entries()) {
  assert(clip.tempo === 1 && clip.at >= bounds[i].at && clip.at + clip.duration <= bounds[i].end, `Fala ${clip.id} deve caber no título correspondente sem acelerar`);
}
assert(Math.abs(narration.clips[5].at - referenceTiming.chatStart) < .2, 'A fala do chat deve começar junto da conversa');
console.log('Native footage duration, natural speed and all seven narration/title windows agree.');
