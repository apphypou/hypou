# Gate de homologação iOS (não é autorização de produção)

O gate de Apple Simulator sem backend (`iosApp/check-on-mac.sh`) verifica as
fixtures offline. Não verifica servidor, Apple/Google Sign-In, notificações,
LiveKit nem distribuição. Este segundo preflight só valida que o **artefato
Debug de homologação já compilado** foi configurado de acordo com o ambiente
explicitamente aprovado. Nenhuma etapa aqui publica ou toca produção.

## Pré-requisitos que o responsável precisa validar

1. Projeto Supabase de homologação **separado**, hostname confirmado por outro
   canal/registro e chave publicável **sb_publishable_…** desse projeto. Não
   fornecer JWT, service_role, sb_secret, senha ou chave de assinatura.
2. Configuração de schema/RLS, RPCs, funções e buckets correspondente ao
   contrato do app em homologação. Duas contas exclusivamente de QA, dois
   itens sintéticos e provedor de e-mail de teste. Não utilizar conta real.
3. Xcode 26/iOS 26 e JDK 17+, com o commit candidato limpo. O gate offline
   existente precisa passar antes da homologação.

## Build e preflight local

Crie `native-kmp/iosApp/HypouConfig.local.xcconfig` (já ignorado pelo Git)
localmente no Mac, com `HYPOU_STAGING_ENABLED=YES`,
`HYPOU_STAGING_HOST=<hostname aprovado, sem esquema>` e
`HYPOU_STAGING_PUBLIC_KEY=<chave publicável isolada>`. Não registre a chave
num comando, log, issue, arquivo de evidência ou no repositório.

Use o Xcode Debug, somente no ambiente aprovado; o bundle interno esperado é
`app.hypou.kmp.dev`. Mantenha `HYPOU_PREVIEW_INFO_PLIST=Info.plist` para OTP
sem callback. Para links de e-mail, use `Info-PreviewLinks.plist` **somente**
depois dos três redirects exatos e modelo de e-mail verificados no sandbox;
veja `feature-account/STAGING-CALLBACKS.md`. Não use a URL de produção.

Antes de abrir o artefato recém-compilado, a partir de `native-kmp`:

```sh
python3 iosApp/qa/test-staging-preflight.py
python3 iosApp/qa/staging-preflight.py /caminho/HypouKMP.app \
  --approved-host '<hostname aprovado independentemente>' \
  --platform iPhoneSimulator --mode otp
```

Em um iPhone de QA a plataforma é `iPhoneOS`; para a prévia com callbacks,
o modo é explicitamente `preview-links`. O preflight rejeita bundle Release,
plataforma divergente, configuração incompleta, hostname diferente, chave
não publicável ou esquema indevido. Não emite conteúdo do plist.

**Importante:** o script não sabe se o hostname informado é de produção.
A verificação independente do operador é obrigatória. A forma publicável
da chave também não prova a origem nem a validade dela. Nenhuma comunicação
com servidor, assinatura, instalação ou autenticação é executada pelo script.

## Evidências seguintes (somente após confirmação da homologação)

- Gate JVM, sem rede: em `native-kmp`,
  `./gradlew -PjvmOnly=true :shared:jvmTest :feature-account:jvmTest :feature-explore:jvmTest :feature-market:jvmTest :feature-comms:jvmTest :bridge:jvmTest`
  (dependências já disponíveis; os testes usam mocks, não o serviço real).
- Mac: `bash iosApp/check-on-mac.sh <UDID>` valida as fixtures offline e
  gera o receipt Apple; não serve como prova de integração.
- Auth: cadastro/OTP, retomada, recuperação, logout e troca de identidade A→B;
  confirmar que o estado anterior não reaparece e operações privadas negadas
  não são exibidas como sucesso.
- Explore/propostas/chat: apenas itens e conversas das contas sintéticas;
  validar estados reais, consentimentos e confirmações antes de cada gravação.
- Mídia: upload/recebimento/visualização e falhas com dados sintéticos;
  reiniciar e trocar contas, preservar isolamento.
- Apple/Google, APNs, LiveKit, links universais e assinatura TestFlight têm
  pré-requisitos de integração/entitlements separados. Não os considerar
  aprovados por este preflight ou pela execução offline.

A evidência mínima a registrar são cenário, plataforma, commit e resultado
observado, sem tokens, códigos de confirmação, e-mails ou URLs assinadas.
