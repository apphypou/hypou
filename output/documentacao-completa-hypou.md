# Documentação geral do Hypou

**Edição revisada 2.0**  
**Data de referência:** 3 de setembro de 2026  
**Escopo:** aplicativo iOS e Android, site de testes, painel administrativo e backend Supabase.

Este documento apresenta o Hypou em linguagem clara, explica como o produto funciona e registra os principais pontos técnicos, operacionais e de governança.

> Este material descreve o sistema observado. Ele não substitui revisão jurídica, auditoria de segurança, validação financeira ou aprovação das lojas.

## Sumário

1. [Como usar este documento](#1-como-usar-este-documento)
2. [O Hypou em linguagem simples](#2-o-hypou-em-linguagem-simples)
3. [Como o aplicativo funciona](#3-como-o-aplicativo-funciona)
4. [Descoberta, swipe e compatibilidade](#4-descoberta-swipe-e-compatibilidade)
5. [Proposta e conclusão da troca](#5-proposta-e-conclusão-da-troca)
6. [Conversa, chamadas e notificações](#6-conversa-chamadas-e-notificações)
7. [Confiança, privacidade e segurança](#7-confiança-privacidade-e-segurança)
8. [Superfícies e responsabilidades](#8-superfícies-e-responsabilidades)
9. [Visão técnica](#9-visão-técnica)
10. [Dados e regras essenciais](#10-dados-e-regras-essenciais)
11. [Integrações externas](#11-integrações-externas)
12. [iOS e Android](#12-ios-e-android)
13. [Painel administrativo](#13-painel-administrativo)
14. [Identidade visual e experiência](#14-identidade-visual-e-experiência)
15. [Qualidade e validação](#15-qualidade-e-validação)
16. [Aprovação e controle de mudanças](#16-aprovação-e-controle-de-mudanças)
17. [Mudanças recentes incorporadas](#17-mudanças-recentes-incorporadas)
18. [Riscos e decisões pendentes](#18-riscos-e-decisões-pendentes)
19. [Glossário](#19-glossário)
20. [Fontes de verdade](#20-fontes-de-verdade)
21. [Inventário detalhado de rotas](#21-inventário-detalhado-de-rotas)
22. [Modelo de domínio detalhado](#22-modelo-de-domínio-detalhado)
23. [Dicionário de dados](#23-dicionário-de-dados)
24. [Funções de banco e invariantes](#24-funções-de-banco-e-invariantes)
25. [Edge Functions e serviços externos](#25-edge-functions-e-serviços-externos)
26. [Storage, mídia e arquivos](#26-storage-mídia-e-arquivos)
27. [Autenticação, onboarding e ciclo de sessão](#27-autenticação-onboarding-e-ciclo-de-sessão)
28. [Observabilidade, analytics e governança administrativa](#28-observabilidade-analytics-e-governança-administrativa)
29. [Design system e padrões de interface](#29-design-system-e-padrões-de-interface)
30. [Comandos, CI e processo de entrega](#30-comandos-ci-e-processo-de-entrega)

## 1. Como usar este documento

Este material atende dois públicos:

- Quem quer entender o negócio sem termos técnicos pode priorizar as seções 2 a 7.
- Quem precisa operar, testar ou evoluir o sistema deve consultar também as seções técnicas e de governança.

Quando o texto histórico e o sistema divergirem, devem prevalecer o código atual, as migrations aplicadas e as configurações de release.

## 2. O Hypou em linguagem simples

O Hypou é um aplicativo de trocas entre pessoas. Em vez de começar pela pergunta “quanto custa?”, ele começa por “o que eu tenho e o que eu gostaria de receber?”.

### A ideia central

Transformar objetos parados em novas possibilidades. A pessoa publica o que não usa, encontra algo interessante e propõe uma troca utilizando um ou mais itens próprios.

### Que problema ele resolve

- Reduz o atrito de vender um item primeiro para só depois comprar outro.
- Ajuda pessoas com interesses compatíveis a se encontrarem.
- Organiza proposta, conversa, confirmação e avaliação em um único lugar.
- Dá nova utilidade a bens parados e incentiva um consumo mais circular.

### O que o Hypou não é

| Tema | Explicação |
|---|---|
| Loja | O Hypou aproxima pessoas. Os itens pertencem aos usuários e a negociação acontece entre elas. |
| Banco | Um ajuste em dinheiro pode ser combinado, mas o pagamento ocorre fora do aplicativo. |
| Serviço de entrega | As partes combinam local, horário e forma de entrega. |
| Garantia absoluta | Recursos de segurança ajudam, mas encontros e pagamentos ainda exigem cautela dos participantes. |

### Para quem existe

O Hypou atende pessoas que possuem objetos em bom estado, gostam de descobrir oportunidades e aceitam negociar diretamente. Também pode ser útil para comunidades locais, colecionadores, estudantes, famílias e pessoas interessadas em consumo consciente.

## 3. Como o aplicativo funciona

1. **Entrar:** a pessoa acessa com e-mail, Google ou Apple e confirma os termos aplicáveis.
2. **Montar o perfil:** informa nome, foto, localização e categorias de interesse.
3. **Publicar:** cadastra um item com fotos, descrição, condição, valor de referência e localização.
4. **Descobrir:** navega pelos cartões, pesquisa, favorita ou demonstra interesse usando o swipe.
5. **Propor:** escolhe de um a três itens próprios e pode sugerir um ajuste em dinheiro.
6. **Conversar:** quando a proposta é aceita, surge uma conversa com mensagens, mídia e chamadas.
7. **Concluir:** as duas partes confirmam a entrega e podem avaliar a experiência.

### Por que o valor existe?

O valor é uma referência para aproximar itens compatíveis. Ele ajuda o algoritmo e a proposta, mas não transforma o Hypou em intermediador de pagamentos.

### Canais da experiência

| Canal | Função |
|---|---|
| Aplicativo iOS e Android | Experiência principal de cadastro, descoberta, troca, chat, chamadas e notificações. |
| Site público e beta | Apresentação institucional, termos, privacidade e cadastro de testadores. |
| Painel administrativo | Operação de usuários, itens, trocas, denúncias, métricas, testadores e incidentes. |

## 4. Descoberta, swipe e compatibilidade

A tela de descoberta funciona como uma vitrine personalizada. O objetivo é mostrar itens relevantes sem transformar a experiência em uma planilha de preços.

- **Cartões:** destacam mídia, nome, condição, localização e informações essenciais.
- **Swipe:** permite registrar interesse ou avançar para o próximo item.
- **Busca:** oferece filtros por texto, categoria, condição e faixa de valor.
- **Favoritos:** guarda itens para consulta posterior.
- **Shorts:** apresenta produtos por meio de vídeos curtos.

O sistema compara o valor de referência e as margens aceitas pela pessoa. Categoria e interesse aumentam a relevância. Itens próprios, itens inativos, pessoas bloqueadas e conteúdos descartados são filtrados.

Quando existem poucas recomendações, o aplicativo pode apresentar itens ativos recentes para evitar uma tela vazia.

### Mídia dos itens

| Tipo | Uso | Regra prática |
|---|---|---|
| Fotos | Apresentação principal | Até 10 imagens, com ordem e enquadramento ajustáveis. |
| HEIC/HEIF | Fotos capturadas por iPhone | No iOS, a seleção utiliza conversão nativa para JPEG. |
| Vídeo | Demonstração do estado e funcionamento | Um vídeo por item, com miniatura e validação de formato e tamanho. |

## 5. Proposta e conclusão da troca

A proposta registra o que cada pessoa oferece. O banco impede que um item seja negociado por alguém que não seja o dono ou quando ele já não está disponível.

1. O interessado escolhe até três itens próprios.
2. Pode existir uma compensação em dinheiro apenas como informação da negociação.
3. O dono do item desejado aceita ou recusa.
4. Quem enviou pode cancelar enquanto a proposta estiver pendente.
5. Quando aceita, o sistema cria uma conversa exclusiva.
6. Cada participante confirma sua parte da entrega.
7. A troca termina somente depois das duas confirmações.
8. Após a conclusão, os participantes podem se avaliar.

| Estado | Significado | Próximo passo |
|---|---|---|
| Proposta | Oferta aguardando decisão | Aceitar, recusar ou cancelar. |
| Aceita | Negociação aberta | Combinar entrega e confirmar os dois lados. |
| Concluída | As duas partes confirmaram | Avaliar a experiência. |
| Recusada ou cancelada | Negociação encerrada | O histórico é preservado para contexto e segurança. |

Itens, participantes e confirmações críticas são protegidos por regras do banco, não apenas pela interface.

## 6. Conversa, chamadas e notificações

A comunicação é liberada dentro de uma negociação aceita. Isso reduz abordagens fora de contexto e mantém o histórico ligado à troca.

| Recurso | Funcionamento |
|---|---|
| Mensagens | Texto, imagens, vídeos e áudios ficam organizados na conversa. |
| Chamadas | Participantes podem iniciar chamadas por LiveKit. |
| Notificações | Avisos internos e push direcionam para o contexto correto. |
| Histórico | Exclusões são lógicas e preservam registros necessários para auditoria. |

Comportamentos importantes:

- Mensagens recebidas podem ser marcadas como lidas.
- Uma conversa arquivada pode voltar quando chega uma nova mensagem.
- Bloqueios impedem novas mensagens, chamadas e propostas nos dois sentidos.
- Tokens de dispositivo permitem push por APNs no iOS e FCM no Android.
- Links internos levam diretamente à conversa, proposta ou tela correspondente.

## 7. Confiança, privacidade e segurança

O Hypou combina recursos visíveis com controles internos de autorização.

| Proteção | O que o usuário percebe | O que acontece no sistema |
|---|---|---|
| Autenticação | Entrada por e-mail, Google ou Apple | Sessão validada pelo Supabase Auth. |
| Privacidade | Termos e avisos nos fluxos | Aceites e dados necessários são registrados. |
| Bloqueio | Interrompe contato com outra pessoa | Novas interações são impedidas nos dois sentidos. |
| Denúncia | Permite relatar pessoa ou item | O caso fica disponível para moderação. |
| Suspensão | A conta perde acesso | Regras impedem operações do usuário suspenso. |
| Exclusão | O usuário pode solicitar remoção | Uma função dedicada conduz o processo previsto. |

Ainda são recomendados:

- Revisão jurídica dos termos e da política de privacidade.
- Definição formal de retenção, exclusão e atendimento à LGPD.
- Teste de segurança independente antes de uma escala pública relevante.
- Procedimentos para incidentes e denúncias graves.
- Orientações para encontros presenciais e conteúdos proibidos.

### Nome no cadastro beta

Coletar nome, e-mail e plataforma é coerente com a finalidade de enviar e organizar convites. A política de privacidade deve declarar finalidade, retenção e canal de exclusão desses dados.

## 8. Superfícies e responsabilidades

O Hypou possui superfícies separadas para públicos e riscos diferentes.

### Aplicativo nativo

É o produto principal. Roda em iPhone e Android, empacotado com Capacitor e integrado a câmera, galeria, teclado, notificações e links internos.

### Site público e beta

Apresenta a marca, os documentos legais e o cadastro para testes. O formulário solicita nome, e-mail e escolha entre iPhone e Android.

### Painel administrativo

Permite que pessoas autorizadas acompanhem usuários, itens, trocas, denúncias, métricas, testadores e incidentes.

### Backend

O Supabase concentra autenticação, banco PostgreSQL, arquivos, atualizações em tempo real, regras de acesso e funções de servidor.

### Papéis administrativos

| Papel | Responsabilidade |
|---|---|
| Moderador | Consultar e moderar usuários, itens, trocas e denúncias dentro das permissões recebidas. |
| Administrador | Acessar áreas operacionais e ações sensíveis previstas no sistema. |
| Dono do produto | Autorizar escopo, releases e decisões de negócio. |

O navegador entrega o site público, o beta, os documentos legais e o painel. A experiência completa de trocas permanece no aplicativo nativo.

## 9. Visão técnica

A interface é construída em React e TypeScript e empacotada para iOS e Android com Capacitor. Os dados e as regras centrais ficam no Supabase.

| Camada | Tecnologia central | Responsabilidade |
|---|---|---|
| Cliente | React, TypeScript e Vite | Telas, navegação, interação e validações imediatas. |
| Nativo | Capacitor 8 | Integração com recursos de iOS e Android. |
| Backend | Supabase e PostgreSQL | Identidade, dados, arquivos, regras, eventos e funções. |
| Tempo real | Supabase Realtime | Atualização de chat, chamadas e estados. |
| Chamadas | LiveKit | Salas e tokens para comunicação. |
| Entrega | Vercel, TestFlight e Google Play | Distribuição controlada do site e dos aplicativos. |

## 10. Dados e regras essenciais

O banco é a fonte de verdade para a propriedade dos itens, a participação nas trocas e as ações permitidas.

| Domínio | Principais registros | Finalidade |
|---|---|---|
| Identidade | Perfis, interesses, papéis e suspensões | Personalização e controle de acesso. |
| Catálogo | Itens, fotos, vídeos, favoritos e swipes | Oferta e preferências. |
| Trocas | Propostas, itens envolvidos e avaliações | Negociação com estados claros. |
| Comunicação | Conversas, mensagens, chamadas e notificações | Continuidade da negociação. |
| Segurança | Bloqueios, denúncias e limites | Prevenção e moderação. |
| Crescimento | Lista de espera, testadores e eventos | Convites e aprendizado. |
| Operação | Incidentes, uptime, auditoria e configurações | Saúde e responsabilidade operacional. |

Regras críticas:

- Somente o dono altera o próprio item e sua mídia.
- Uma pessoa não propõe troca pelo próprio item.
- Itens inativos, trocados ou excluídos não entram em novas negociações.
- Cada participante confirma apenas o seu lado.
- A troca não termina antes das duas confirmações.
- Avaliações só existem depois da conclusão.
- Usuários bloqueados não iniciam novas interações entre si.

Mudanças no banco são registradas em migrations históricas. Depois de aplicadas, não devem ser reescritas; qualquer correção deve nascer como uma nova migration.

## 11. Integrações externas

| Integração | Uso | Cuidado operacional |
|---|---|---|
| Supabase | Autenticação, banco, storage, Realtime e funções | RLS, migrations, segredos e limites. |
| Google | Login Android, FCM e Play Console | OAuth, SHA-1, conta de serviço e arquivos fora do Git. |
| Apple | Login, APNs e TestFlight | Entitlements, certificados e envio manual do Archive. |
| LiveKit | Chamadas de voz e vídeo | Segredos no servidor e expiração de sessões. |
| Vercel | Site público e painel | Preview antes de produção e rollback. |
| Serviços de IA e preço | Sugestões e apoio administrativo | Resultado tratado como sugestão e chaves protegidas. |

Chaves, arquivos de assinatura, `.env` e `google-services.json` nunca devem entrar no Git.

## 12. iOS e Android

As duas plataformas entregam a mesma proposta de produto, com adaptações para permissões, login, câmera, notificações, assinatura e distribuição.

| Tema | iOS | Android |
|---|---|---|
| Identificador | `app.hypou.mobile` | `app.hypou.mobile` |
| Testes | TestFlight | Teste interno do Google Play |
| Login social | Apple e Google | Google com cliente OAuth reconhecido |
| Push | APNs | Firebase Cloud Messaging |
| Fotos | Conversão nativa de HEIC quando necessário | Galeria nativa e validação de formatos |
| Entrega | Archive manual pelo Xcode | AAB assinado enviado ao Google Play |

### Estado observado

- **Android:** versão 2 (1.0) publicada no teste interno com a identidade visual oficial. Produção ainda não foi liberada.
- **iOS:** ícone oficial preparado e número de build atualizado para 29. O Archive e o envio ao TestFlight permanecem manuais.

Antes de qualquer release, devem ser executados diagnósticos móveis, testes essenciais e validações de assinatura, permissões, login social, push e mídia em aparelho físico.

## 13. Painel administrativo

O painel é uma superfície de operação, moderação e governança.

| Área | Finalidade |
|---|---|
| Dashboard | Resumo operacional e indicadores. |
| Usuários e itens | Consulta, moderação e suspensão. |
| Trocas e denúncias | Atendimento, segurança e resolução de problemas. |
| Métricas | Aquisição, engajamento e investimento. |
| Testadores beta | Filtro por plataforma, exportação de e-mails e controle de convites. |
| Incidentes e uptime | Registro do estado do serviço. |
| Equipe | Gestão de administradores e moderadores. |
| Lançamento | Configurações e decisões controladas. |

Princípios:

- Cada pessoa recebe apenas a permissão necessária.
- Ações sensíveis devem deixar rastro de auditoria.
- Dados pessoais só devem ser exportados com finalidade definida.
- Moderadores não devem receber poderes de gestão de equipe.
- O painel deve mostrar dados reais ou estados vazios claros.

## 14. Identidade visual e experiência

A marca atual utiliza fundo escuro, ciano luminoso, branco e acentos em rosa e roxo. O símbolo oficial combina a letra `h` com setas circulares, reforçando a ideia de troca.

- **Direção visual:** tecnologia acessível, energia jovem, contraste e movimento.
- **Componentes:** botões, cards, badges, diálogos e navegação usam padrões compartilhados.
- **Mídia:** fotos e vídeos são protagonistas.
- **Acessibilidade:** contraste, áreas de toque, foco, safe areas e teclado precisam ser verificados.

Trocar o ícone no projeto não atualiza uma versão já instalada. Uma nova build precisa ser distribuída, e a imagem da ficha da loja pode ter um processo de revisão próprio.

## 15. Qualidade e validação

| Camada | Validação |
|---|---|
| Código | Typecheck, lint e testes automatizados. |
| Web | Build, preview e rotas públicas e administrativas. |
| Banco | Migrations, lint, contratos de tipos e schema remoto. |
| Mobile | Preflight, doctor, build e instalação em aparelho ou simulador. |
| Experiência | Login, onboarding, feed, proposta, chat, chamadas e permissões. |
| Release | Versão, assinatura, notas, faixa e destino correto. |

Na última referência verificada, o projeto passou no typecheck, lint sem erros, 747 testes automatizados e build web. A verificação completa do dump do schema remoto depende do Docker Desktop.

Automação não substitui testes com foto HEIC real, permissões, notificações, qualidade de chamada, teclado, legibilidade e um fluxo completo entre duas contas.

## 16. Aprovação e controle de mudanças

Nem toda alteração precisa da mesma cerimônia. A aprovação deve ser proporcional ao risco, ao alcance e à dificuldade de reversão.

Mudanças como coletar o nome do testador não exigem uma autorização técnica especial da Apple ou do Google. Porém, exigem aprovação interna, compatibilidade com a política de privacidade e uma migration rastreável.

| Tipo de mudança | Aprovação recomendada | Evidência antes de liberar |
|---|---|---|
| Texto ou ajuste visual | Produto ou design | Revisão visual, acessibilidade e build. |
| Fluxo funcional | Dono do produto e revisão técnica | Critério aceito, testes e rollback. |
| Banco ou regra crítica | Revisão técnica responsável | Migration nova, contratos e integridade. |
| Dados pessoais ou termos | Produto, privacidade e jurídico | Finalidade, aviso, retenção e direitos. |
| Autenticação ou segurança | Revisão técnica e de segurança | Teste em aparelho e menor privilégio. |
| TestFlight ou Play interno | Autorização explícita do dono do produto | Checklist, versão, assinatura e grupo correto. |
| Produção | Autorização explícita de negócio e operação | QA completo, monitoramento e rollback. |
| Segredos e assinatura | Responsável autorizado pela conta | Armazenamento seguro e nenhum segredo no Git. |

### Registro mínimo de uma mudança importante

- O que mudou e por quê.
- Quem aprovou e qual ambiente será afetado.
- Quais testes foram executados.
- O que ficou pendente.
- Como observar o resultado.
- Como voltar atrás se necessário.
- Data, versão e referência do commit ou migration.

## 17. Mudanças recentes incorporadas

| Mudança | Situação documentada | Impacto |
|---|---|---|
| Identidade visual | Ícones iOS e Android atualizados e imagem enviada ao Google Play | Nova build é necessária para atualizar o ícone instalado. |
| Android | AAB versão 2 distribuído no teste interno | Testadores recebem a atualização pela Play Store. |
| iOS | Build 29 preparada com novo ícone | O TestFlight depende do Archive e upload manual. |
| Fotos do iPhone | Seleção iOS converte HEIC para JPEG | Reduz falhas no WKWebView. |
| Cadastro beta | Nome, e-mail e escolha entre iPhone e Android | Convites podem ser organizados por plataforma. |
| Painel de testadores | Filtro e exportação de e-mails | Separa listas de iOS e Android. |
| Supabase | Migrations de plataforma e nome | Banco e formulário permanecem alinhados. |

Ainda precisam de confirmação:

- Testar uma foto HEIC real na versão enviada ao TestFlight.
- Completar e revisar a ficha pública do Google Play antes da produção.
- Manter o uso dos dados do beta restrito à organização dos convites.

## 18. Riscos e decisões pendentes

| Tema | Risco ou lacuna | Próxima decisão |
|---|---|---|
| Liquidez | Poucos itens podem reduzir o valor percebido | Definir cidade inicial e categorias prioritárias. |
| Segurança física | Trocas presenciais envolvem riscos externos | Criar orientações e protocolo de denúncia. |
| Ajuste em dinheiro | Pode parecer um pagamento garantido | Reforçar a responsabilidade das partes. |
| Moderação | O volume cresce junto com a comunidade | Definir SLA e escalonamento. |
| Privacidade | Novos dados alteram obrigações | Revisar LGPD, retenção e exclusão. |
| Custos | Mídia, chamadas e IA crescem com o uso | Criar limites, alertas e orçamento. |
| Lojas | Produção depende de ficha, políticas e testes | Completar questionários e conteúdo. |
| Suporte | O beta gera dúvidas em canais diferentes | Centralizar triagem e comunicação. |

Hipóteses que precisam de dados reais:

- Os usuários encontram itens compatíveis com frequência suficiente.
- O swipe ajuda a descobrir sem esconder informações importantes.
- A proposta com até três itens é simples de entender.
- O chat reduz abandono e melhora a segurança.
- A confirmação bilateral representa a conclusão real.
- A comunidade utiliza avaliações e denúncias quando necessário.

## 19. Glossário

| Termo | Significado |
|---|---|
| Item | Objeto cadastrado para possível troca. |
| Proposta | Oferta de um ou mais itens por um item desejado. |
| Troca | Negociação aceita até a confirmação dos participantes. |
| Ajuste | Valor informado como complemento, pago fora do Hypou. |
| Hype | Conversa recém-criada após uma proposta aceita. |
| Swipe | Gesto usado para avançar e registrar uma decisão. |
| Migration | Arquivo histórico que altera o banco de forma rastreável. |
| RLS | Regras do banco que controlam acesso aos registros. |
| AAB | Pacote assinado enviado ao Google Play. |
| Archive | Pacote de distribuição criado no Xcode. |

## 20. Fontes de verdade

- `AGENTS.md` e instruções locais de `src`, `supabase`, iOS e Android.
- Código React e TypeScript.
- Configuração Capacitor e projetos nativos.
- Tipos gerados do Supabase, migrations e Edge Functions.
- `docs/architecture/routing.md`.
- `docs/operations/release.md`.
- `docs/qa/mobile-smoke.md`.
- Suíte Vitest e scripts de release.
- Resultados de validação observados em 3 de setembro de 2026.

> Atualize esta documentação quando mudar a jornada principal, a coleta de dados, as autorizações, uma integração, uma regra crítica do banco, o processo de release ou o estado de distribuição.

## 21. Inventário detalhado de rotas

O roteamento é dividido de acordo com o ambiente. O navegador público não entrega a experiência completa de trocas; o aplicativo nativo não inclui o painel administrativo.

### Site público

| Rota | Acesso | Finalidade |
|---|---|---|
| `/teste` | Público | Cadastro para o beta com nome, e-mail, plataforma e aceite de privacidade. |
| `/termos` | Público | Termos de uso. |
| `/privacidade` | Público | Política de privacidade. |
| Qualquer outra rota pública | Público | Redireciona para `/teste`. |

### Aplicativo nativo

| Rota | Acesso | Finalidade |
|---|---|---|
| `/` e `/login` | Público | Entrada principal e autenticação. |
| `/cadastro` | Público | Criação da conta. |
| `/confirmar-codigo` | Público | Confirmação do e-mail por código. |
| `/recuperar-senha` | Público | Solicitação de recuperação. |
| `/reset-password` | Público | Definição de uma nova senha. |
| `/lista-espera` | Público | Fluxo auxiliar de espera. |
| `/baixar` | Público | Orientação de download. |
| `/onboarding` | Sessão autenticada | Perfil inicial e interesses. |
| `/explorar` | Visível também a visitantes | Feed principal; ações protegidas pedem autenticação. |
| `/item/:itemId` | Redirecionamento | Abre o item dentro da experiência de explorar. |
| `/busca` | Protegido | Pesquisa e filtros de itens. |
| `/shorts` | Protegido | Feed de vídeos curtos. |
| `/partidas` | Protegido | Lista de propostas e trocas. |
| `/match/:matchId` | Protegido | Detalhe de uma proposta ou troca. |
| `/chat` | Protegido | Lista de conversas. |
| `/chat/:conversationId` | Protegido | Conversa específica. |
| `/chamada/:roomName` | Protegido | Sala de chamada LiveKit. |
| `/chamadas` | Protegido | Chamadas perdidas. |
| `/meu-perfil` | Protegido | Perfil do usuário autenticado. |
| `/configuracoes` | Protegido | Conta, privacidade, bloqueios e preferências. |
| `/novo-item` | Protegido | Cadastro de item. |
| `/editar-item/:itemId` | Protegido | Edição de item próprio. |
| `/usuario/:userId` | Protegido | Perfil público de outro usuário. |

`ProtectedRoute` aguarda a resolução da sessão antes de decidir o redirecionamento. Quando uma tela exige onboarding concluído, o perfil é consultado e o usuário é enviado para `/onboarding` se necessário. A URL de retorno é preservada para que a pessoa continue de onde parou após entrar.

### Painel administrativo

| Rota | Papel | Finalidade |
|---|---|---|
| `/admin/login` | Sem sessão administrativa | Login separado. |
| `/admin` | Administrador ou moderador | Dashboard executivo. |
| `/admin/metricas` | Administrador ou moderador | Métricas de produto e investimento. |
| `/admin/usuarios` | Administrador ou moderador | Consulta e suspensão de usuários. |
| `/admin/itens` | Administrador ou moderador | Consulta e moderação de itens. |
| `/admin/matches` | Administrador ou moderador | Propostas e trocas. |
| `/admin/reports` | Administrador ou moderador | Denúncias. |
| `/admin/waitlist` | Administrador ou moderador | Lista de espera. |
| `/admin/testadores-beta` | Administrador ou moderador | Testadores, plataformas e convites. |
| `/admin/status` | Administrador ou moderador | Incidentes e uptime. |
| `/admin/assistente` | Rota de staff; função restrita | Assistente administrativo com controle no servidor. |
| `/admin/membros` | Somente administrador | Gestão da equipe. |
| `/admin/lancamento` | Somente administrador | Configuração de lançamento. |

Alterações na separação entre essas três superfícies exigem atualização dos testes de `domainRouting`, build web e build móvel.

## 22. Modelo de domínio detalhado

### Perfil e onboarding

- O cadastro por e-mail exige aceite dos termos.
- A senha deve possuir pelo menos oito caracteres, uma letra e um número.
- Domínios reservados como `.test`, `.example`, `.invalid` e `.localhost` são rejeitados.
- A confirmação usa um código de seis dígitos e oferece reenvio com intervalo de segurança.
- O onboarding coleta perfil e categorias de interesse.
- Nome é necessário na etapa de perfil.
- Pelo menos uma categoria é necessária para avançar na etapa de interesses.
- Se o usuário pular o onboarding, o sistema marca a etapa como concluída e preserva dados já informados.
- O perfil pode armazenar nome, avatar, biografia, telefone, localização textual, latitude, longitude e aceites.
- Ao salvar interesses, a lista anterior é substituída integralmente pela nova seleção.

### Itens

| Regra | Comportamento |
|---|---|
| Propriedade | Somente o dono insere ou altera o item e sua mídia; a equipe pode moderar o estado. |
| Estado | `active` entra no feed, `traded` representa um item trocado e `deleted` é exclusão lógica. |
| Obrigatórios | Ao menos uma foto, nome, categoria, condição, valor, localização e descrição. |
| Valor mínimo | A interface exige referência de pelo menos R$ 1,00. |
| Nome | Validação de criação limita a 120 caracteres. |
| Fotos | Até 10 imagens; posição, foco e escala preservam o enquadramento. |
| Vídeo | No máximo um vídeo por item. |
| Margens | Padrões de 15% acima e 10% abaixo orientam a compatibilidade. |
| Alteração de valor | Bloqueada enquanto o item participa de uma proposta ou troca aceita. |
| Exclusão | `soft_delete_item` preserva o histórico necessário. |
| Conclusão | Itens envolvidos são desativados ou marcados como trocados por regra do banco. |

### Descoberta

`recommended_items` considera itens ativos de outras pessoas, remove bloqueios bilaterais e exclui swipes já registrados. Para cada item do usuário, o sistema calcula uma faixa de aceitação usando o valor e as margens.

A relevância combina valor e categoria:

- Valor e categoria compatíveis recebem prioridade máxima.
- Compatibilidade somente de valor recebe prioridade intermediária.
- Itens sem correspondência direta podem aparecer com prioridade menor para manter o feed útil.
- Em caso de mais de um item próprio compatível, o candidato é associado à melhor correspondência.

A busca exclui itens próprios e pessoas bloqueadas. Ela aceita texto no nome ou descrição, categoria, condição, faixa de preço e ordenação. A interface usa debounce para evitar requisições a cada tecla e pagina os resultados.

### Proposta, troca e avaliação

- Uma proposta exige sessão autenticada.
- O proponente oferece de um a três itens próprios.
- Todos os itens oferecidos devem estar ativos e pertencer ao proponente.
- O item desejado deve estar ativo e pertencer a outra pessoa.
- Bloqueio em qualquer direção impede a proposta.
- A soma dos itens oferecidos e do ajuste opcional precisa alcançar o mínimo aceito pelo item desejado.
- O ajuste em dinheiro é normalizado para valor não negativo e identifica quem pagaria.
- Propostas antigas recusadas ou canceladas podem ser removidas para permitir uma nova tentativa equivalente.
- `match_items` registra todos os itens e os respectivos lados da negociação.
- Uma conversa única é criada quando a proposta é aceita.
- Uma troca só entra em `completed` após as duas confirmações.
- Ao concluir, outras negociações abertas que usam os mesmos itens são canceladas.
- A avaliação exige uma troca concluída, participantes diferentes, nota de 1 a 5 e no máximo um registro por avaliador e troca.

### Conversa

| Tipo | Conteúdo | Mídia | Regra |
|---|---|---|---|
| `text` | Texto da pessoa | Não | Apenas participante autenticado e não bloqueado. |
| `image` | Legenda opcional | `chat-media` | Imagem validada por formato e tamanho. |
| `video` | Legenda opcional | `chat-media` | Vídeo validado e limitado. |
| `audio` | Referência da gravação | `chat-media` | Formato e tamanho validados. |
| `system` | Evento do fluxo | Não | Criado por funções ou triggers. |

O destinatário pode definir `read_at`; o remetente não pode alterar essa confirmação. `read_at` não volta para `null`. Campos de identidade da mensagem são imutáveis. Conteúdo e mídia só podem ser editados pelo remetente. A exclusão usa `soft_delete_message`.

### Chamadas

- A chamada só pode ser iniciada por participante da conversa.
- Um bloqueio impede o início.
- A função `livekit-token` cria o token e registra a sessão.
- Uma sessão pode passar por `ringing`, aceite, recusa, chamada perdida e encerramento.
- Apenas quem chama ou recebe pode entrar na sala.
- Existe proteção contra mais de uma chamada ativa por conversa.
- `expire_ringing_calls` encerra chamadas que ficaram tocando além do limite.
- Chamadas perdidas podem gerar mensagem de sistema e notificação.

## 23. Dicionário de dados

O schema público possui 36 tabelas tipadas e a view `public_profiles`.

### Identidade e acesso

| Tabela | Responsabilidade |
|---|---|
| `profiles` | Perfil completo, dados de onboarding e preferências do usuário. |
| `public_profiles` | View com a parcela pública dos perfis. |
| `user_categories` | Categorias de interesse associadas ao usuário. |
| `user_roles` | Papéis `admin`, `moderator` e `user`. |
| `user_suspensions` | Suspensões, motivos, responsáveis e eventual liberação. |

### Catálogo e descoberta

| Tabela | Responsabilidade |
|---|---|
| `items` | Cadastro principal dos itens e seu estado. |
| `item_images` | Fotos, ordem, foco e enquadramento. |
| `item_videos` | Vídeo do item, miniatura, visualizações e metadados. |
| `video_likes` | Curtidas únicas em vídeos. |
| `favorites` | Itens favoritados por cada usuário. |
| `swipes` | Decisões tomadas no feed. |

### Trocas e reputação

| Tabela | Responsabilidade |
|---|---|
| `matches` | Proposta, participantes, estado, confirmações e ajuste financeiro. |
| `match_items` | Itens de cada lado da proposta. |
| `ratings` | Avaliações após trocas concluídas. |

### Comunicação

| Tabela | Responsabilidade |
|---|---|
| `conversations` | Canal único vinculado à negociação. |
| `messages` | Mensagens, mídia, leitura e exclusão lógica. |
| `conversation_archives` | Arquivamento individual por usuário. |
| `conversation_hype_states` | Controle da conversa nova ainda não aberta. |
| `call_sessions` | Estado e participantes das chamadas. |
| `notifications` | Notificações internas. |
| `device_tokens` | Tokens APNs e FCM por usuário e plataforma. |
| `user_app_presence` | Indicação de atividade recente do aplicativo. |

### Segurança

| Tabela | Responsabilidade |
|---|---|
| `blocked_users` | Bloqueios entre pessoas. |
| `reports` | Denúncias de usuários ou itens. |
| `ai_validation_throttle` | Controle de frequência das validações automáticas. |

### Crescimento e produto

| Tabela | Responsabilidade |
|---|---|
| `waitlist` | Lista de espera e conversão. |
| `beta_testers` | Nome, e-mail, plataforma, aceite e status do convite. |
| `product_events` | Eventos de jornada e engajamento. |
| `acquisition_attribution` | Origem de aquisição informada pelo usuário. |
| `marketing_spend` | Investimento por período e canal. |
| `nps_responses` | Respostas de satisfação. |

### Operação

| Tabela | Responsabilidade |
|---|---|
| `system_incidents` | Incidentes operacionais. |
| `incident_updates` | Atualizações de cada incidente. |
| `uptime_checks` | Medições de disponibilidade. |
| `observability_events` | Alertas e erros técnicos sanitizados. |
| `admin_audit_logs` | Registro de ações sensíveis da equipe. |
| `site_settings` | Configurações operacionais do site e lançamento. |

Todas as tabelas públicas relevantes usam RLS e políticas explícitas. Funções `SECURITY DEFINER` devem definir `search_path`, validar o usuário e limitar permissões de execução.

## 24. Funções de banco e invariantes

### Funções de domínio expostas

| Função | Responsabilidade |
|---|---|
| `create_proposal` | Valida itens, propriedade, bloqueios, valor e cria uma proposta. |
| `accept_match` | Permite que o destinatário aceite a proposta. |
| `reject_match` | Permite recusar a proposta. |
| `cancel_match` | Cancela proposta ou negociação dentro das regras. |
| `confirm_trade_delivery` | Registra a confirmação do participante correto. |
| `get_my_matches` | Retorna propostas e trocas já agregadas para o usuário. |
| `get_user_ratings_with_items` | Retorna avaliações com contexto dos itens. |
| `recommended_items` | Calcula recomendações por valor, margem e categoria. |
| `nearby_items` | Consulta itens por coordenadas e raio. |
| `get_waitlist_position` | Retorna posição na lista de espera. |
| `register_beta_tester` | Valida e registra nome, e-mail, plataforma e aceite. |
| `soft_delete_item` | Realiza exclusão lógica do item. |
| `soft_delete_message` | Realiza exclusão lógica da mensagem. |
| `toggle_video_like` | Alterna curtida idempotente no vídeo. |
| `increment_video_view` | Incrementa visualização de vídeo. |
| `notify_push` | Enfileira ou solicita notificação push. |
| `expire_ringing_calls` | Expira chamadas que ficaram tocando. |
| `set_app_presence` | Atualiza a presença do aplicativo. |
| `record_database_uptime_check` | Registra verificação independente do banco. |

### Funções de autorização

| Função | Pergunta respondida |
|---|---|
| `has_role` | O usuário possui determinado papel? |
| `is_staff` | O usuário é administrador ou moderador? |
| `is_user_suspended` | Existe suspensão ativa? |
| `is_item_owner` | O usuário é dono do item? |
| `is_match_participant` | O usuário participa da troca? |
| `is_conversation_participant` | O usuário participa da conversa? |
| `is_conversation_blocked` | A conversa está bloqueada por uma das partes? |

### Invariantes protegidas por triggers e funções

- IDs de usuários, itens e criação do match não podem ser alterados pelos participantes.
- `confirmed_by_a` só pode ser alterado por `user_a`.
- `confirmed_by_b` só pode ser alterado por `user_b`.
- Estados terminais não podem voltar para estados abertos.
- Uma troca não pode ser concluída diretamente pelo cliente.
- Existe uma conversa por match.
- Há no máximo três itens por lado.
- Campos de identidade de mensagens não podem ser reescritos.
- Usuários suspensos não podem criar itens, swipes, mensagens ou alterar negociações.
- Bloqueios e suspensões são verificados novamente no banco, mesmo que a interface seja contornada.

## 25. Edge Functions e serviços externos

O repositório possui dez Edge Functions implantáveis e uma pasta compartilhada.

| Função | Autorização | Finalidade |
|---|---|---|
| `admin-ai-chat` | Equipe autorizada | Assistente do painel com contexto administrativo controlado. |
| `admin-health-check` | Equipe autorizada | Verificações de saúde dos serviços. |
| `admin-members` | Administrador | Gestão dos membros da equipe. |
| `admin-stats` | Equipe autorizada | Agregações e indicadores do painel. |
| `admin-waitlist` | Equipe autorizada | Operação da lista de espera. |
| `delete-account` | Usuário autenticado | Exclusão da própria conta. |
| `livekit-token` | Participante válido | Token temporário para uma chamada. |
| `send-auth-email` | Fluxo de autenticação | Envio de códigos e mensagens de acesso. |
| `send-push` | Serviço autorizado | Entrega por APNs ou FCM e limpeza de tokens inválidos. |
| `validate-item-price` | Usuário autenticado e limitado | Sugestão de preço e validação com serviços externos. |

`_shared` concentra código reutilizado e não representa uma função implantada separadamente.

Segredos como chaves de Apple, Firebase, LiveKit, provedores de e-mail e serviços de IA pertencem ao ambiente de servidor. A interface recebe apenas respostas já filtradas.

## 26. Storage, mídia e arquivos

### Categorias de arquivos

| Conteúdo | Destino lógico | Regra de acesso |
|---|---|---|
| Avatar | Área de perfil | O usuário grava no próprio caminho; leitura segue a política do perfil. |
| Fotos do item | Mídia de catálogo | O dono grava; itens ativos podem ser exibidos aos usuários elegíveis. |
| Vídeo e miniatura | Mídia de catálogo | O dono grava; metadados ficam vinculados ao item. |
| Mídia do chat | `chat-media` | Escrita por participante e caminho controlado por usuário/conversa. |

### Formatos e limites observados

| Mídia | Formatos | Limite de referência | Tratamento |
|---|---|---:|---|
| Imagem | JPEG, PNG e WebP | 10 MB | Compressão e redimensionamento quando necessário. |
| HEIC/HEIF | HEIC e HEIF | 15 MB | Conversão para JPEG; no iOS, preferência por conversão nativa. |
| Vídeo | MP4, MOV, M4V e WebM | 50 MB | Miniatura local e upload separado. |
| Áudio | WebM, OGG, MP3, MP4/M4A e AAC | 10 MB | Validação por MIME e extensão. |

O cliente também verifica assinatura real de JPEG, PNG, WebP, HEIC e HEIF, reduzindo a confiança exclusiva na extensão do arquivo.

### Regras de consistência

- O registro de banco só deve apontar para um arquivo realmente enviado.
- Falhas intermediárias precisam remover arquivos órfãos quando possível.
- Substituir vídeo remove o registro anterior antes da nova associação.
- A ordem das fotos é explícita.
- Foco e escala são persistidos para evitar mudanças de enquadramento.
- URLs e caminhos não devem permitir que um usuário grave em área de outra pessoa.

## 27. Autenticação, onboarding e ciclo de sessão

### Métodos de entrada

- E-mail e senha.
- Confirmação por código enviado por e-mail.
- Login Google.
- Login Apple em plataforma compatível.
- Recuperação de senha e retorno por link controlado.

No aplicativo nativo, retornos OAuth usam o esquema `hypou://auth-callback`. A integração precisa reconhecer o bundle/package `app.hypou.mobile` e a assinatura correta da build.

### Guarda de sessão

- A interface aguarda o carregamento da sessão para evitar redirecionamentos prematuros.
- Rotas protegidas preservam o destino original.
- Sessões são restauradas após reabrir o aplicativo.
- Usuários suspensos são bloqueados por regras do banco, não somente por tela.
- O encerramento da conta remove a sessão e conduz o fluxo de exclusão previsto.

### Ciclo de vida móvel

O aplicativo acompanha ida para segundo plano, retorno ao primeiro plano e restauração. Esse ciclo atualiza presença, invalida dados sensíveis ao tempo e reconecta recursos em tempo real quando necessário.

O teclado usa redimensionamento nativo. Safe areas e barras do sistema precisam ser consideradas em telas com navegação inferior, formulários, diálogos e chamadas.

## 28. Observabilidade, analytics e governança administrativa

### Observabilidade técnica

Eventos de erro armazenam informações operacionais como:

- `trace_id` para correlacionar uma ação.
- origem, nível, evento e ação.
- tela e plataforma.
- versão do aplicativo.
- duração e status HTTP quando disponíveis.
- código de erro e metadados sanitizados.

Chaves potencialmente sensíveis como token, senha, autorização, cookie, e-mail, telefone, nome, descrição, mensagem, conteúdo, corpo e URL são filtradas. URLs, e-mails e tokens encontrados em texto também são removidos ou substituídos antes da persistência.

Erros `warn` e `error` podem ser persistidos para usuários autenticados. Eventos informativos ficam no diagnóstico local. Falhas do próprio monitoramento não devem interromper a ação do usuário.

### Eventos de produto

O sistema reconhece eventos como:

- `landing_viewed` e `signup_completed`.
- `onboarding_completed`.
- `app_opened` e `session_started`.
- `search_performed` e `item_viewed`.
- `item_created`, `swipe_created` e `favorite_created`.
- `trade_started`, `trade_accepted` e `trade_completed`.
- `message_sent`.
- `subscription_started`.
- `nps_answered` e `feedback_submitted`.
- `tutorial_started`, `tutorial_step_viewed`, `tutorial_completed` e `tutorial_skipped`.

As propriedades são limitadas a valores simples, com tamanho reduzido. Uma falha de analytics nunca deve impedir troca, mensagem, busca ou cadastro de item.

### Métricas derivadas

| Métrica | Derivação esperada |
|---|---|
| Usuários ativos | Sessões e aberturas no período. |
| Ativação | Cadastro seguido de onboarding e primeira ação útil. |
| Engajamento | Busca, item visto, swipe, favorito e mensagem. |
| Conversão de troca | Propostas iniciadas, aceitas e concluídas. |
| Retenção | Retorno do mesmo usuário em janelas posteriores. |
| NPS | Distribuição de promotores, neutros e detratores. |
| Aquisição | Origem, investimento e conversão por canal. |

### Auditoria administrativa

Ações sensíveis de staff são registradas em `admin_audit_logs`, incluindo ator, ação, alvo, metadados e data. Suspensão e reativação de usuários usam RPC dedicada e deixam evidência no banco.

## 29. Design system e padrões de interface

### Princípios

- Interface escura e tecnológica com alto contraste.
- Ciano como cor principal e energia visual da marca.
- Rosa e roxo como acentos de ação, celebração e destaque.
- Cards arredondados, superfícies translúcidas e profundidade moderada.
- Mídia como protagonista da descoberta.
- Movimento curto para orientar, sem atrasar ações.

### Padrões compartilhados

| Padrão | Uso |
|---|---|
| `ScreenLayout` | Estrutura base das telas do aplicativo. |
| Navegação inferior | Acesso rápido às áreas principais. |
| Cards de item | Descoberta, busca, favoritos e contexto de troca. |
| Diálogos | Confirmações e decisões sensíveis. |
| Toasts | Resultado breve de uma ação. |
| Skeletons | Carregamento sem mudança brusca de layout. |
| Badges | Estados, contagens e sinais de operação. |
| Botões neon | Ações principais com a identidade da marca. |

### Requisitos de acessibilidade e responsividade

- Contraste suficiente entre texto e fundo.
- Áreas de toque confortáveis.
- Estado de foco perceptível.
- Rótulo acessível para ícones e controles.
- Conteúdo utilizável com aumento de texto.
- Respeito a safe areas no iPhone e a recortes no Android.
- Comportamento correto com teclado aberto.
- Botão voltar do Android coerente com navegação e diálogos.
- Redução de movimento quando solicitada pelo sistema, sempre que aplicável.

O visual atual do swipe foi aprovado e deve ser preservado. Alterações futuras precisam ser comparadas em iOS e Android para evitar divergência entre plataformas.

## 30. Comandos, CI e processo de entrega

O projeto exige Node `>=22 <25`. Os comandos locais devem usar:

```bash
PATH="/opt/homebrew/opt/node@22/bin:$PATH"
```

### Validações de código

```bash
npm run typecheck
npm run lint
npm test
npm run build:web
npm run build:mobile
```

### Validações de banco

```bash
npm run db:migrations
npm run db:types
npm run db:contracts
```

O dump completo do schema remoto depende do Docker Desktop. Supabase deve ser operado pela CLI, nunca pelo navegador.

### Mobile

```bash
npm run mobile:doctor
npm run mobile:doctor:android
npm run mobile:preflight -- --android
```

Comandos de apoio:

```bash
npm run ios:sim
npm run ios:sim:static
npm run android:debug-apk
npm run android:release-aab
```

### Gates do Android

Antes de aceitar um APK ou AAB:

- Testes Android direcionados e suíte completa devem passar.
- TypeScript, ESLint e build móvel devem passar.
- Android doctor, Gradle tests e Android Lint devem passar.
- A assinatura deve ser verificada.
- O pacote não pode conter URL de desenvolvimento, source map ou segredo.
- O login Google precisa funcionar com o certificado da build.
- Câmera, galeria, vídeo, FCM, deep links e LiveKit precisam de teste em aparelho físico.
- Uma atualização assinada pela mesma chave deve preservar os dados do aplicativo.

### Release web

1. Enviar uma branch identificável.
2. Validar a preview em `/teste` e `/admin`.
3. Aprovar a promoção para produção.
4. Manter rollback disponível.

### Release iOS

1. Executar `npm run mobile:doctor`.
2. Validar login, feed, proposta, chat, perfil e permissões.
3. Gerar a build pelo fluxo de release.
4. Criar o Archive manualmente no Xcode.
5. Conferir versão, assinatura e ícone.
6. Enviar ao TestFlight somente com autorização explícita.

As credenciais de App Store Connect ficam fora do Git. O usuário é responsável pelo Archive e pelo envio manual quando esse for o fluxo escolhido.

### Release Android

1. Executar `npm run mobile:doctor:android`.
2. Rodar o checklist em emulador e aparelho físico.
3. Gerar AAB de release assinado.
4. Conferir `versionCode`, `versionName`, assinatura e conteúdo do pacote.
5. Enviar para a faixa de teste correta.
6. Publicar em produção somente com autorização explícita.

Google Play exige Play App Signing, conta autorizada e `google-services.json` oficial fora do Git. APK de debug não deve ser publicado.

### Disciplina de entrega

- Preservar mudanças existentes no worktree.
- Não alterar `.env`, credenciais ou arquivos não relacionados.
- Fazer mudanças pequenas e revisáveis.
- Não criar commit, push, Archive ou publicação sem solicitação explícita.
- Usar commits identificáveis e registrar o que foi verificado.
- Informar claramente qualquer etapa que não tenha sido executada.

---

**Hypou - Troque, economize, realize.**
