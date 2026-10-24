# HYPOU no Diffusion Studio

Prévia vertical de 10 segundos, 1080×1920, com edição conduzida pelo agente.
A composição usa capturas nativas do HYPOU, Plus Jakarta Sans, fundo original da vitrine e narração feminina Marin já produzida.

## Operar pelo agente

- Abrir em segundo plano: `npm run preview`.
- Editar `index.tsx`; o aplicativo recompila ao salvar.
- Verificar: `npm run typecheck` e `npm run check`.
- Inspecionar quadros: `diffusion capture hypou-preview -t 1.5 3.3 5.7 7.9 9.3`.
- Inspecionar áudio: `diffusion probe assets/mix.wav` e `diffusion waveform assets/mix.wav`.
- O MCP local está em `http://127.0.0.1:3274/mcp`, cadastrado no Codex como `diffusion-studio`.
- A documentação da versão instalada fica em `/Applications/Diffusion Studio.app/Contents/Resources/docs`.
- Exportar apenas quando solicitado: `diffusion export hypou-preview <caminho-absoluto.mp4>`.

Os assets são links para os materiais existentes em `../hypou-tutorial/public`. Não mova essa pasta sem atualizar os links.
A versão desktop 0.210.0 exige login no Diffusion Studio para carregar o editor. A composição reutiliza a narração existente. Transcrição, análise semântica e geração pela API também exigem uma conta e podem consumir créditos.
