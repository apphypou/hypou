import {execFileSync} from 'node:child_process';
import {mkdirSync} from 'node:fs';
import {resolve} from 'node:path';

const output = resolve('../../output/hypou-bora-trocar');
mkdirSync(output, {recursive: true});
const command = (file, args) => execFileSync(file, args, {stdio: 'inherit'});
const remotion = (args) => command(resolve('node_modules/.bin/remotion'), args);
const ffmpeg = (args) => command('ffmpeg', ['-y', '-hide_banner', '-loglevel', 'warning', ...args]);
const python = process.env.HYPOU_AUDIO_PYTHON || 'python3';
const audioOnly = process.argv.includes('--audio-only');
command(python, ['scripts/audio.py', output]);
if (!audioOnly) remotion(['bundle', 'src/index.tsx']);

for (const [id, base, duration] of [['BoraTrocar', '24s', 24], ['BoraTrocarShort', '8s', 8]]) {
  const picture = resolve(output, `hypou-interativo-${base}-sem-audio.mp4`);
  if (!audioOnly) remotion(['render', 'build', id, picture, '--codec=h264', '--crf=17', '--concurrency=4', '--muted']);
  ffmpeg(['-i', picture, '-i', resolve(output, `interactive-mix-${base}.wav`), '-map', '0:v:0', '-map', '1:a:0', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '256k', '-ar', '48000', '-t', String(duration), '-movflags', '+faststart', resolve(output, `hypou-interativo-${base}.mp4`)]);
}
