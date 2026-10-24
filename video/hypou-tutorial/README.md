# HYPOU — sua primeira troca

Tutorial original de 48 segundos, vertical 1080 × 1920, 30 fps. Nova composição e nova trilha de narração; não utiliza trechos de vídeos anteriores. Preserva a marca, Plus Jakarta Sans e as imagens aprovadas da vitrine.

## Conteúdo

1. Explorar e tocar no coração.
2. Selecionar um item, entender a opção de dinheiro e enviar a proposta.
3. Acompanhar em Trocas, aguardar e identificar uma proposta aceita.
4. Abrir o chat, combinar os detalhes e confirmar somente depois da troca.

O exemplo central usa o mesmo par MacBook Pro / iPhone, com Wilson e Marina fictícios. As capturas vêm dos componentes reais do HYPOU rodando em um shell nativo iOS local. A fixture `capture/` bloqueia rede e usa dados em memória. `HYPOU_TUTORIAL_SCENE=pending` prepara a proposta aguardando resposta; o padrão `accepted` demonstra o estado posterior à aceitação pela outra pessoa. A mudança entre estados no vídeo é uma elipse didática, não uma aceitação automática do app. Toques e enquadramentos são animados sobre capturas verificadas. Não houve envio a usuários reais.

## Voz e som

Narração nova gerada pela OpenAI, modelo `gpt-realtime-2.1`, voz `cedar`, português brasileiro. API Realtime por WebSocket, PCM 24 kHz. `narration.json` contém o roteiro, e `scripts/voice.mjs` recebe a chave apenas por `OPENAI_API_KEY`. Áudio e manifestos são gerados em `build/hypou-tutorial/voice/`, fora do Git. O áudio mantém a velocidade original. O vídeo informa o uso de voz de IA.

Referências oficiais consultadas: [modelo](https://developers.openai.com/api/docs/models/gpt-realtime-2.1), [descontinuações](https://developers.openai.com/api/docs/deprecations), [eventos de áudio](https://developers.openai.com/api/docs/guides/realtime-conversations).

Efeitos pontuais Mixkit sob [Sound Effects Free License](https://mixkit.co/license/#sfxFree), com fontes e hashes em `public/sfx-sources.json`. Os arquivos brutos permanecem nos artefatos locais de build; não redistribua como pacote de efeitos.

## Reprodução

Use Node 22 ou 24. Instale as dependências com `npm install`. Neste workspace, `node_modules` reaproveita as dependências locais da ferramenta Remotion, sem reutilizar composição ou edição de outro filme.

- `node scripts/voice.mjs` gera a narração com uma chave configurada no ambiente.
- `npm run typecheck`, `npm run lint`, `npm test` verificam o projeto e a sincronização.
- `HYPOU_AUDIO_PYTHON=/caminho/python-com-numpy npm run render` monta a trilha e exporta o MP4 e SRT para `output/hypou-tutorial/`.
- Captura nativa: execute `npm run mobile:doctor` na raiz e depois o Vite com `--config video/hypou-tutorial/capture/vite.config.ts`. O bundle local usa `app.hypou.tutorialpreview`, sem substituir a instalação de produção.

## Prévia clean — 10 segundos

A composição `HypouCleanPreview` demonstra a nova direção visual, preservando o tutorial de 48 segundos. Abra `http://localhost:3000/HypouCleanPreview` com o Studio rodando. Usa o mesmo fundo vetorial do motion Bora Trocar, títulos curtos, uma ação por vez, aproximação do coração e painel de oferta em foco.

Narração feminina nova: Marin, `gpt-realtime-2.1`, em português brasileiro. Roteiro e direção em `narration-preview.json`. Gere com `node scripts/voice.mjs narration-preview.json ../../build/hypou-clean-preview/voice`; monte os efeitos discretos com `scripts/preview-audio.py`. A prévia possui áudio integrado ao Studio, em `public/clean-preview/mix.wav`. Não inclui trechos de vídeo pré-renderizados. A confirmação de envio é uma anotação editorial sobre a demonstração local, sem operação na conta de produção.
