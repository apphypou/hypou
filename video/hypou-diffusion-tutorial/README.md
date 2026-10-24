# HYPOU — tutorial completo

Vídeo completo em `output/hypou-diffusion-tutorial/HYPOU-tutorial-completo.mp4`, na raiz do repositório.

Composição original no Diffusion Studio, vertical 1080 × 1920, 30 fps, 1min53s. Use Node 22 ou 24.

O roteiro cobre perfil, cadastro de item, desejos e itens salvos, Explorar, navegação por deslize, fotos, filtros, oferta com item/dinheiro, envio, acompanhamento em Trocas, aceite pela outra pessoa, chat e conclusão presencial. A mesma identidade usa Plus Jakarta Sans, fundo #191A18 e formas originais ciano/rosa. Não contém trechos de filmes anteriores.

## Reprodução e edição por agente

```sh
npm run preview
npm run typecheck
npm run check
```

O documento é `index.tsx`; salvar atualiza a composição no editor. `timeline.json` registra os capítulos. `narration.json` mantém o roteiro e a direção de voz. `captions.json` registra as legendas e `output/hypou-diffusion-tutorial/captions.srt`, na raiz do repositório, oferece as legendas separadas.

## Voz e mídia

Narração feminina Marin, OpenAI `gpt-realtime-2.1`, português brasileiro. Áudio em velocidade natural, sem aceleração; efeitos de clique Mixkit discretos, com licença e origem em `sfx-sources.json`. O vídeo identifica a voz gerada por IA. Os arquivos e manifestos de voz ficam em `media/voice/`; nenhuma chave está no projeto.

As telas são capturas nativas do HYPOU com dados locais de demonstração, usando Wilson e Marina e os mesmos produtos aprovados para a vitrine. O exemplo de proposta usa MacBook Pro e iPhone; iate e casa aparecem somente na navegação. `video/hypou-tutorial/capture/` importa os componentes reais e define estados iniciais apenas durante a compilação offline, sem alterar o app de produção. A mudança de aguardando para aceito é uma passagem didática identificada no vídeo. Os indicadores de toque e deslize são editoriais; não representam envio de mensagens a usuários reais.

`assets/` reúne links locais para as mídias. Preserve os caminhos relativos dentro do repositório ao mover este projeto. A exportação usa H.264/AAC a 30 fps conforme `package.json`.

## Câmera 3D

A revisão `HYPOU-tutorial-zoom-3D.mp4` usa uma única câmera em perspectiva sobre as capturas completas. `ScreenMotion.tsx` renderiza a tela em Three.js, dentro de uma surface do Diffusion Studio. `motion.json` contém os tempos das telas, posições da câmera e coordenadas dos gestos. Os movimentos de aproximação e reenquadramento são contínuos; o plano mantém a captura integral, com as bordas saindo naturalmente do enquadramento durante closes. Os indicadores de toque pertencem ao mesmo plano 3D, acompanhando sua inclinação e posição. A narração original permanece inalterada.

As texturas são carregadas dos caminhos locais registrados em `motion.json`, com espera explícita antes de capturar/exportar. Ao mover o repositório, atualize esses caminhos. O vídeo anterior permanece disponível.
