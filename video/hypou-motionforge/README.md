# Hypou — Parado aí?

Anúncio original de 20 segundos, 1080 × 1920, 30 FPS. Projeto independente do aplicativo nativo; não adiciona rotas web.

## Editar e renderizar

Use Node >=22 <25. Neste Mac: `export PATH=/opt/homebrew/opt/node@22/bin:$PATH`.

```sh
npm ci
npm run dev
npm run typecheck
npm run lint
npm run render
```

A composição `Hypou20` exporta `../../output/hypou-motionforge/hypou-20s-vertical.mp4`. O áudio é muxado diretamente do WAV para preservar o sincronismo. `src/Film.tsx` contém a montagem e os movimentos; `src/Product.tsx` contém os recortes ilustrativos da interface. Todo movimento deriva do frame atual.

Os rótulos e ações foram conferidos em `SwipeCard`, `SwipeActionButtons`, `SwipeOverlays`, `BottomNav`, `SelectItemDialog` e `Match`. Os itens e valores são exemplos, identificados na tela como demonstração ilustrativa. O match depende do aceite da proposta; o anúncio não promete troca automática. O CTA aponta para o beta em `hypou.app/teste`, pois os links das lojas no app ainda são placeholders.

As fotos e a marca vêm do próprio aplicativo. Plus Jakarta Sans acompanha sua licença OFL em `public/assets/OFL.txt`. A trilha é original, sintetizada sem samples; `scripts/score.py` a reproduz usando Python + numpy. Para recriar o WAV de entrega:

```sh
python3 scripts/score.py
ffmpeg -y -i public/score-raw.wav -af loudnorm=I=-15:TP=-1.5:LRA=7 -ar 48000 -c:a pcm_s16le public/score.wav
```
