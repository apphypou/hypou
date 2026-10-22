# Capacidade e operação

O alvo de planejamento é 10 mil contas cadastradas. Concorrência, usuários ativos,
minutos de chamada, uploads e consumo de IA são variáveis independentes. Os testes
locais não certificam capacidade de produção nem aprovação nas lojas.

## Ambientes

Use Node 22. Configure `VITE_SUPABASE_URL`, `VITE_SUPABASE_PUBLISHABLE_KEY` e
`VITE_APP_ENV` por ambiente. A configuração `staging` rejeita o projeto de produção.
Chaves administrativas nunca usam o prefixo `VITE_`.

O histórico remoto de migrations pode conter arquivos duplicados. Não os altere.
Para validar mudanças sobre um schema existente, obtenha um dump **somente de
schema** com `npm run db:dump`. Registre separadamente a última migration aplicada
correspondente àquele snapshot. O bootstrap abaixo recria somente o schema público
do contêiner descartável `supabase_db_hypou-scale-local`; não aceita URL remota.
Use `npm run db:snapshot:public` para exportar somente `public` para `/tmp/hypou-public-schema.sql`.
O dump padrão inclui Storage e serve para inspeção; não o restaure sobre Storage
já inicializado. As políticas/buckets de Storage precisam de validação própria.
Para reproduzir o Storage localmente, `npm run db:dump` exporta o schema e
`npm run db:storage:settings` exporta apenas os limites e configurações dos buckets.
Restaure com `npm run db:local:storage -- /tmp/hypou-remote-schema.sql /tmp/hypou-storage-settings.json`.
Esse comando substitui as políticas de objetos e configura buckets somente no
contêiner descartável; não copia arquivos nem dados pessoais da produção.

```sh
npm run db:local:start
npm run db:local:bootstrap -- /tmp/public-schema.sql 20260926140000
npm run db:local:seed
npm run db:contracts:local
HYPOU_LOAD_USERS=100 HYPOU_LOAD_SECONDS=60 npm run test:load:local
HYPOU_LOAD_USERS=500 HYPOU_LOAD_SECONDS=3600 npm run test:load:local
HYPOU_LOAD_USERS=1000 HYPOU_LOAD_SECONDS=600 npm run test:load:local
```

O timestamp é um exemplo de baseline, não deve avançar sem um novo snapshot.
A fixture contém 10 mil perfis, 100 mil anúncios e 1 milhão de mensagens fictícias.
Somente a fixture local desativa triggers para gerar dados; os testes de contrato
usam PostgREST com grants, RLS e triggers reais.
Os contratos locais também exercitam upload e download privados, rejeição de
terceiros, bloqueio do bucket legado e expiração de links assinados. Prepare o
Storage antes de executar `npm run db:contracts:local`.
O gerador de carga usa JWTs locais
por usuário e mede inbox, busca e histórico. Não simula chamadas, mídia, escritas,
reconexões nem toda a distribuição de históricos; valide essas cargas em staging.
Não execute o gerador contra produção. Ele rejeita hosts remotos.

O comando de início configura o gateway descartável para 4.096 conexões; o padrão
local de 512 pode provocar resets antes de medir a capacidade das consultas.
O PostgREST local usa um pool de 40 conexões. A alteração recria somente seu
contêiner sem volumes e reinicia o gateway; execute antes da carga, nunca durante.
O banco local deve manter capacidade para esse pool e para Auth, Storage e Realtime.
Para uma instância já iniciada, use `npm run db:local:tune`. Essa configuração
vale apenas para o contêiner local e precisa ser reaplicada se ele for recriado.
Não execute builds/testes paralelos à carga. Registre também limites de conexões,
CPU/memória e configuração do pool ao comparar ambientes.

## Ordem de implantação

Em atualizações de um ambiente existente, implante o worker que entende
`chat_media_cleanup` antes da migration `20261021230000`, que começa a enfileirar
esse tipo de tarefa. Valide a remoção de um anexo fictício no staging antes de
aplicar a mesma alteração em produção.

1. Provisione staging separado e restaure o schema e as políticas de Storage.
2. Aplique as novas migrations, sem editar as históricas. Ajuste
   `runtime_settings.storage_public_origin` para a URL do ambiente.
3. Configure `BACKGROUND_WORKER_SECRET` na Edge Function e o mesmo segredo no
   Vault como `background_worker_secret`; `project_url` deve apontar ao ambiente.
   Mantenha `PUSH_HOOK_SECRET`, credenciais APNs/FCM e OpenRouter no servidor.
4. Configure `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` e
   `APPLE_CLIENT_ID` para revogação Sign in with Apple. A chave deve autorizar
   Sign in with Apple; não suponha que a chave de APNs atende a esse requisito.
5. Implante `process-background-jobs` e as demais funções alteradas. Verifique um
   trabalho real de cada tipo antes de liberar o cliente que agenda tarefas.
6. Confirme que `hypou-background-jobs` executa a cada 10 segundos, que os segredos
   do Vault estão disponíveis e que a fila drena. Sem o worker, publicação e
   exclusão permanecem pendentes; isso bloqueia lançamento.
7. Cadastre MFA dos administradores e valide uma conta de recuperação antes de
   liberar o painel. Recuperação de fator exige operador autorizado do projeto
   Supabase e verificação de identidade; não remova a exigência AAL2.
8. Execute `npm run typecheck`, `npm run lint`, `npm test -- --maxWorkers=2`,
   `npm run test:edge`, `npm run build:web`, `npm run db:contracts` e
   `npm run mobile:preflight` (Android: `npm run mobile:preflight -- --android`).
9. Valide os fluxos completos em dispositivos e staging antes de publicar.

`npm run release:readiness` verifica a presença dos segredos necessários, funções
ativas, agendamentos, fila sem atrasos/falhas e bucket privado. O upload iOS e a
geração de AAB de release exigem esse check. Ele não revela valores de segredos
e não comprova sua validade junto aos provedores, nem substitui carga e aparelhos.

Os clientes anteriores continuam usando `create_proposal` com dois argumentos por
meio do valor padrão da função atual. Clientes antigos não podem enviar novos anexos ao bucket público legado; devem atualizar para o fluxo privado. Leituras históricas só são desativadas quando o bucket está vazio. Apps sem autorização de IA não podem acionar
análise automática. Backend, filas e documentos de privacidade devem estar prontos
antes da distribuição do novo cliente. Reverta o cliente somente se compatível;
para banco, prefira correção aditiva. Não reverta permissões para contornar falhas.

## Filas, falhas e privacidade

A fila tem limite global de seis trabalhos em execução, lotes de três, lease de
cinco minutos e cinco tentativas com espera crescente. Ajuste capacidade apenas
após medir duração, backlog, limites dos provedores e custos. Um worker atrasado
não pode finalizar o lease de outro. Moderação compara a versão do anúncio antes
de processar e antes de publicar. Wishes são avaliados em lotes de 200, com
unicidade por desejo/anúncio. Trabalhos concluídos são removidos após sete dias.

Alertar quando o trabalho mais antigo pendente ultrapassar dois minutos, quando
houver falhas definitivas ou quando o backlog crescer continuamente. Inspecione
`background_jobs` por status, idade e tipo; não exporte payloads com conteúdo
pessoal para logs. Investigue a causa antes de recolocar um trabalho `failed` na
fila e zerar suas tentativas. Nunca repita ações de usuários reais para testar.

Push usa recibos por dispositivo e identificador de agrupamento no provedor.
Uma falha entre aceitação pelo provedor e gravação do recibo ainda pode causar
reenvio; não há promessa de entrega exatamente uma vez. Chamadas mantêm o caminho
imediato e dependem também de Realtime/push e reconciliação no app.

Exclusão registra uma tarefa e suspende novas ações antes de encerrar a sessão
local. O worker remove arquivos antes da identidade; falhas ficam disponíveis
para tentativa posterior. Monitore exclusões pendentes e cumpra o prazo comunicado
na política. Contas Apple precisam confirmar a autorização no iOS; valide também
as alternativas de atendimento para titulares sem acesso ao dispositivo.

Apagar uma mensagem com anexo privado revoga novos acessos do destinatário e
registra `chat_media_cleanup` na mesma transação. O worker remove o arquivo;
até esse processamento, um link assinado já emitido pode continuar válido.
Monitore também esse tipo de tarefa. A exclusão de uma conta remove os arquivos
de toda conversa eliminada em cascata, inclusive anexos do outro participante.

## Metas e liberação

Para a carga representativa acordada: p95 de APIs críticas até 1 s, erros/timeouts
abaixo de 1%, nenhuma violação de acesso ou integridade. Execute 500 simultâneos por
60 minutos, 1.000 por 10 minutos e estabilidade por quatro horas. Registre mistura
de operações, distribuição dos dados, configuração do ambiente e denominadores.
Inclua chamadas, mídia, dispositivos lentos e retomadas simultâneas em testes próprios.

Libere coortes de 100, 500, 2.000 e 10.000 contas. Interrompa a expansão se houver
falha de autorização/privacidade, fila crescente, erro acima da meta ou custo fora
do teto. Defina o teto financeiro antes da expansão. Meça compute, banco, Storage,
egresso/CDN, minutos de participantes LiveKit e análises IA, normalizados por DAU.

## Recuperação e observabilidade

`npm run ops:health` verifica o site e uma leitura pública do backend a partir de
um processo externo. A leitura do banco exige uma resposta JSON com formato válido,
além do status HTTP. O workflow recebe a configuração diretamente e não instala
dependências do aplicativo. O workflow `External availability` executa a cada cinco minutos quando a variável de repositório `HYPOU_MONITOR_ENABLED=true`. Configure `HYPOU_SUPABASE_URL`, `HYPOU_SITE_URL` e o segredo público `HYPOU_SUPABASE_PUBLISHABLE_KEY`; confirme custos/minutos do GitHub Actions e notificações de falha. Conecte falhas ao
canal operacional acordado; sem execução externa e destinatário configurado não
há monitoramento independente ativo. O app registra falhas de renderização e
oferece recuperação; isso não substitui diagnóstico nativo de crashes/ANRs.

Mantenha backups do banco **e dos objetos de Storage**; backups PostgreSQL não
contêm os arquivos. Faça a restauração em projeto isolado, valide contagens,
checksums de amostras, permissões e URLs, e meça RPO/RTO. Teste a indisponibilidade
dos provedores, recuperação das filas e expiração de URLs privadas. Registre a
política de retenção e o tratamento de exclusões nos backups. Nunca aponte um app
público a uma restauração sem verificar esses controles.

Para ensaiar a recuperação dos dados fictícios, execute `npm run db:local:recovery`
com a fixture local preparada e sem outros testes ou escritas em execução. O
comando usa exclusivamente `supabase_db_hypou-scale-local`, gera um dump de
`auth`, `public` e `storage`, restaura em outro banco temporário e compara o
conteúdo de todas as tabelas, políticas, grants e RLS. Também verifica que um
participante lê as mensagens e um terceiro não. Ao terminar, remove somente seu
banco temporário e o dump, inclusive se uma verificação falhar. Os tempos medidos
são do ensaio local; não estabelecem RPO/RTO de produção. Esse ensaio não inclui
bytes dos arquivos de Storage, Vault, cron nem credenciais dos provedores.

## Backup local criptografado

```bash
npm run ops:backup
npm run ops:backup:verify -- .local/backups/ARQUIVO.tar.aesgcm
```

O snapshot contém schema e dados de public/auth/storage e objetos dos buckets.
A criptografia é AES-256-GCM; a chave fica no Keychain do macOS, serviço
`hypou-local-backup-encryption`, fora do repositório. Arquivos temporários têm
permissão restrita e são removidos após a operação. O dump pode usar pg_dump
local e credenciais temporárias do CLI sem depender do Docker.

A verificação autentica e abre o arquivo, conferindo as entradas necessárias.
Ela **não** comprova restauração do banco. A restauração deve ser ensaiada em
ambiente isolado, respeitando os schemas gerenciados da plataforma. Dumps e
objetos são capturados em momentos diferentes: este procedimento não substitui
PITR nem garante snapshot atômico entre banco e arquivos. Não aplica retenção
ou cópia externa automaticamente. Para recuperação de perda do computador,
proteja uma cópia externa do arquivo e da chave separadamente. Nunca coloque
a chave em logs, argumentos de comandos, issues ou no Git.


## Reservas de estoque ao excluir uma conta

A migration `20261022050000` libera as unidades reservadas antes de apagar uma
negociação e reconcilia contadores antigos com o registro de reservas. Ela não
consome nem repõe estoque e mantém as reservas de outras negociações. Deve ser
aplicada antes de considerar o fluxo de exclusão de conta validado em um ambiente.
A reconciliação bloqueia brevemente escritas em itens; aplique a migration em uma
transação. O gate `npm run db:contracts` exige essa versão antes de uma publicação.
