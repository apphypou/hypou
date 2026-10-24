# HYPOU — prévia de 20 segundos

Projeto editável no Diffusion Studio. Reaproveita as capturas nativas do tutorial de 1min52s, com dados de demonstração. As passagens de tela e os indicadores de toque são montados editorialmente sobre essas capturas, preservando o funcionamento mostrado no tutorial. A passagem para a proposta aceita é identificada como exemplo após o aceite.

A interface ocupa o quadro inteiro, sem moldura de aparelho ou perspectiva. Sequência: deslize entre anúncios, segunda foto do iPhone, item do perfil, oferta do MacBook pelo iPhone, proposta enviada, aceite e chat. O final informa que é necessário ter conta e que os dados são de demonstração. Não há confirmação automática de uma troca nem promessa de resultado.

`sources.json` registra as telas de origem e a música Mixkit “Gimme that Groove!”, de Michael Ramir C., sob a licença https://mixkit.co/license/#musicFree. `audio-cues.json` registra os efeitos Mixkit sincronizados com os novos gestos; as licenças e hashes dos efeitos permanecem no manifesto original referenciado. A trilha estéreo está em `media/mix.wav`.

```sh
npm run open
npm run typecheck
npm run check
diffusion export hypou-appstore-preview /caminho/absoluto/HYPOU-App-Store-20s.mp4
```

Entrega: `output/hypou-appstore-preview/HYPOU-App-Store-20s.mp4`, relativa à raiz do repositório. H.264, 886×1920, 30fps; AAC estéreo a 48kHz, alvo de 256kbps. `poster-5s.png` registra o quadro padrão de 5 segundos. Os arquivos anteriores são preservados. Nenhum upload para a App Store faz parte deste projeto; o material precisa passar pela revisão da Apple quando enviado.

Os caminhos de mídia em `index.tsx` são absolutos para este checkout. Ao movê-lo, ajuste a função `media`. O diretório de dependências reaproveita as versões já instaladas no projeto Diffusion do tutorial.
