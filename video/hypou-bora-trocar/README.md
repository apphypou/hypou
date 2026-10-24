# HYPOU — Bora trocar

Motion original em 1080 × 1920, 30 fps. A revisão interativa dura 24 segundos e tem um corte de 8 segundos. Mantém preto, ciano, rosa, Plus Jakarta Sans e o logo oficial das vitrines aprovadas. Não usa cenas ou animações de outro vídeo.

## Conteúdo e captura

As artes de vitrine tinham produtos ilustrativos inseridos nas imagens, não anúncios de uma conta de produção. `capture/` monta os mesmos itens em uma conta fictícia local, importando os componentes nativos reais do aplicativo. Iate e casa aparecem na exploração. A proposta e o chat mantêm MacBook Pro ↔ iPhone 18 Pro Max. A fotografia dos produtos vem das próprias artes aprovadas, preservada em janelas SVG; nenhum novo produto é inventado para substituir a referência.

O pacote de Simulator é `app.hypou.motionpreview`. O cliente de dados é local e a política `connect-src 'none'` impede acesso à produção. Não envia mensagens ou propostas reais. A conta usada na antiga captura de Chat/Propostas é representada pelo perfil fictício Wilson. Não existe uma conta de produção com aqueles anúncios criados para a vitrine.

As capturas em `public/assets/capture/` são do iPhone Simulator. `capture/observations.json` registra os estados e ações observados. O vídeo anima essas capturas com indicadores de toque, movimento lateral e resposta ao envio de mensagem; os tempos foram editados para apresentação e não medem o desempenho do aplicativo. O encerramento identifica os dados fictícios e a voz gerada por IA.

## Narração e efeitos

A voz é da OpenAI, modelo `gpt-4o-mini-tts`, voz `marin`, em português brasileiro. O texto e a direção estão em `narration.json`. As credenciais são lidas do ambiente e nunca salvas no projeto. Os WAV e o manifesto de geração ficam em `build/hypou-audio/voice`, ignorado pelo Git.

Os efeitos são da Mixkit. Fontes, licença e hashes estão em `sfx-sources.json`. A licença permite incorporar efeitos ao vídeo, mas não redistribuir os arquivos de efeitos isolados ou com o código. Os originais ficam somente no cache ignorado `build/hypou-audio/mixkit`. A mixagem reduz os efeitos durante as falas e preserva margem de pico.

## Reprodução

Use Node 22. Na pasta deste projeto:

```sh
npm ci
npm run typecheck
npm run lint
python3 scripts/fetch-sfx.py
# OPENAI_API_KEY deve estar no ambiente, nunca neste arquivo.
python3 scripts/voice.py
HYPOU_AUDIO_PYTHON=/caminho/python-com-numpy npm run render
```

Para atualizar somente a mixagem, use `npm run render -- --audio-only`. Os vídeos anteriores permanecem em `output/hypou-bora-trocar`. A revisão usa o prefixo `hypou-interativo`.

A captura nativa é preparada da raiz do repositório, com Node 22: `npm run mobile:doctor`, seguido de `vite build --config video/hypou-bora-trocar/capture/vite.config.ts`. O bundle é instalado apenas no pacote de demonstração do Simulator; não é um build de distribuição.

Documentação de voz: https://developers.openai.com/api/docs/guides/text-to-speech
Licença dos efeitos: https://mixkit.co/license/#sfxFree
