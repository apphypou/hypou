# Hypou — Design System

## Escopo e identidade

Hypou é um aplicativo nativo iOS/Android para negociar itens por troca, dinheiro ou ambos. O site público e o painel administrativo são superfícies separadas; não reproduzir o app no navegador.

A interface interna prioriza conteúdo e legibilidade. O fundo cinza escuro mantém os halos suaves em ciano e rosa da marca. Evitar repetir brilhos, gradientes e efeitos de vidro em cada componente. Login, cadastro e onboarding têm composição própria e não devem receber mudanças indiretas ao refinar as telas internas.

Tom de voz: português brasileiro, simples, seguro e profissional. Preferir “troca”, “proposta”, “item”, “valor de mercado” e “condição do item”. Evitar jargão técnico, linguagem elitista e emojis decorativos em rótulos de estado.

## Cores e superfícies

A fonte oficial dos tokens é `src/index.css`, mapeada em `tailwind.config.ts`. Usar classes semânticas, não valores de cor isolados em componentes.

O `ThemeProvider` mantém o tema escuro. Os tokens claros ainda existem para compatibilidade, mas não representam uma opção de tema disponível ao usuário.

| Token no tema escuro | Valor HSL | Uso |
| --- | --- | --- |
| background | 0 0% 11% | Fundo predominante |
| card | 0 0% 15% | Superfícies |
| foreground | 0 0% 100% | Texto principal |
| primary | 178 88% 48% | Ação principal e negociação |
| primary-foreground | 0 0% 8% | Texto sobre ciano sólido |
| pink | 331 92% 62% | Cancelamento, recusa e acentos da marca |
| success | 142 71% 45% | Conclusão bem-sucedida |
| destructive | 0 84.2% 60.2% | Erros e ações destrutivas |

Cards de conteúdo usam fundo neutro, borda discreta e raio de 20 px. Evitar cards dentro de cards; separar grupos com espaço ou uma linha sutil. Não colorir a borda inteira da proposta conforme seu estado.

Transparência e desfoque ficam concentrados na navegação flutuante e em controles sobre mídia. Não aplicar reflexos, sombras internas ou halos em botões comuns. Sobre fotografias, manter contraste com scrim; não depender da cor da foto para tornar um ícone legível.

## Tipografia e espaçamento

Fonte: Plus Jakarta Sans.

| Nível | Tamanho de referência | Peso |
| --- | --- | --- |
| Título de tela principal | 28 px | 700 |
| Título de tela secundária | 20 px | 600 |
| Seção e campos | 16 px | 600 / 400 |
| Corpo e controles | 14 px | 400 / 600 |
| Metadados | 12 px | 400 / 500 |

Títulos de anúncio no Explorar podem ser maiores conforme o espaço disponível. Não reduzir informações essenciais abaixo de 12 px. Preferir caixa normal; reservar caixa alta para rótulos curtos cuja hierarquia realmente exija.

Texto principal usa foreground; secundário parte de foreground/65 em fundo neutro. Verificar contraste visual em contexto, especialmente sobre imagens. Não usar opacidade no card inteiro para representar estado: preservar leitura e exibir um rótulo.

Usar passos de 4, 8, 12, 16, 20 e 24 px. Margens de tela: 20 px. Padding usual de card: 16 px. Área interativa mínima: 44 × 44 px. A imagem do ícone pode ser menor que sua área de toque.

## Primitivas internas

As classes opt-in em `src/index.css` mantêm consistência sem alterar os componentes de autenticação.

| Classe | Responsabilidade |
| --- | --- |
| app-screen | Escopo dos controles internos; ScreenLayout preserva o fundo atmosférico de hypou-screen |
| app-header | Margens e alinhamento de cabeçalho |
| app-page-title | Título principal |
| app-section-title | Título de seção |
| app-label | Rótulo de formulário |
| app-field | Campo com altura mínima de 48 px, texto de 16 px, raio de 12 px e foco visível |
| app-button-primary | Ação principal ciano, altura mínima de 48 px |
| app-button-secondary | Ação neutra com borda, mesmas proporções |
| app-icon-button | Controle circular de 44 px |
| app-surface | Card neutro com raio de 20 px |

Reutilizar essas classes antes de criar novas variantes. Os componentes legados `NeonButton` e utilitários de autenticação permanecem para seus contextos; não são o padrão de novas telas internas.

Não remover estados de loading, desabilitado, erro ou foco durante ajustes visuais. Sheets e diálogos precisam de fechamento acessível, rolagem e espaço para teclado/safe area.

## Ícones

Preservar os ícones Lucide atuais da navegação inferior. Outros controles usam o conjunto Phosphor já instalado. Não adicionar outra biblioteca apenas para variar aparência.

Manter peso e tamanho coerentes entre ações equivalentes. Coração de interesse preenchido e X de recusa com traço forte; ciano e rosa respectivamente. Ícones sem texto precisam de nome acessível. Estados não podem depender somente de cor.

## Padrões por fluxo

### Explorar

- A foto do item é o protagonista; respeitar seu enquadramento.
- Perfil, salvar, compartilhar e filtro usam superfícies transparentes com contraste suficiente.
- Metadados são secundários ao título e valor.
- Ações de interesse e recusa sem relevo excessivo.
- Não posicionar mensagens sobre os controles principais.

### Propostas

- Cabeçalho com avatar, nome e estado à esquerda; chat à direita.
- Estado ao lado do nome, com ponto colorido e texto legível.
- Divisor discreto antes da miniatura e dos dados do produto.
- Nome, valor e resumo da oferta devem caber sem comprimir o cabeçalho.
- Filtros horizontais permanecem roláveis.

| Estado | Cor |
| --- | --- |
| Em negociação | Ciano / primary |
| Cancelada ou recusada | Rosa / pink |
| Concluída | Verde / success |

Recebida e enviada descrevem direção da proposta, não sucesso. Não confundir o estado de negociação com a direção.

### Chat

Lista compacta com miniatura, pessoa, mensagem recente, data e contexto da troca. Texto e ações continuam legíveis em estados lido, não lido e arquivado. Campo de composição deve respeitar o teclado nativo.

### Perfil

Avatar com iniciais locais se a foto estiver ausente ou falhar. Estatísticas em uma faixa neutra dividida, sem três cards chamativos. Ação de cadastrar item clara, seguida de abas para itens, salvos e desejos. Ações de editar/excluir item ficam separadas do nome e preço.

O Perfil mantém um cabeçalho fixo compacto de 56 px, com o mesmo título `app-page-title` de Chat e Propostas (28 px, negrito) e engrenagem com área de toque de 44 px. O conteúdo rola em uma área abaixo dele, sem sobreposição; o cabeçalho preserva o fundo da tela. Estados vazios de itens, salvos e desejos usam texto direto, sem ícone decorativo em quadrado colorido.

### Formulários

Rótulos claros, campos consistentes, uma ação principal por etapa. Descrição de anúncio permite até 5.000 caracteres conforme validação do produto. “Meus desejos” usa produto procurado e detalhes opcionais; não reintroduzir campos redundantes. Categoria e condição podem usar seletores compactos com área de toque adequada.

## Verificação

Usar Node >=22 <25. Executar `npm run typecheck`, `npm run lint` e `npm test`. Antes de validar iOS, `npm run mobile:doctor`; para Android, `npm run mobile:doctor:android`. Executar `npm run mobile:preflight` (ou `-- --android`) para os contratos móveis.

Conferir no app nativo: Explorar, propostas, chat, perfil, desejos, cadastro/edição de item e configurações. Verificar textos longos, estados vazios, falha de imagem, teclado aberto e safe areas. O roteiro reutilizável está em `docs/qa/design-validation.md`.

Testes de código não substituem inspeção visual. Não afirmar validação em aparelhos/plataformas não utilizados. Não publicar nem enviar a lojas sem autorização explícita.
