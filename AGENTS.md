# HYPOU — instruções para agentes

## Produto e rotas

- Hypou é um aplicativo nativo iOS/Android. Não recrie uma versão web do app.
- O navegador entrega somente o site institucional/beta, termos, privacidade e
  o painel administrativo em `/admin`.
- Preserve a separação entre site público, painel autenticado e shell nativo.

## Ambiente

- Use Node `>=22 <25`. Nunca faça build móvel com Node 25.
- A cópia de trabalho principal é `/Volumes/ADATA SC735/DEV/HYPOU`.
- Não execute builds em `~/Documents/HYPOU`; mantenha pelo menos 15 GB livres
  antes de archives iOS.
- Antes de iOS/TestFlight execute `npm run mobile:doctor`; para Android use
  `npm run mobile:doctor:android`.

## Verificação

- Código TypeScript: `npm run typecheck`, `npm run lint`, `npm test`.
- Web: `npm run build:web`.
- Mobile: `npm run mobile:preflight`; Android aceita `-- --android`.
- Não publique, envie ao TestFlight ou Play Store sem autorização explícita.

## Regras de repositório

- `.env`, credenciais de assinatura, chaves e `google-services*.json` nunca
  entram no Git. Use `.env.example` como modelo.
- `build/`, `dist/`, `*.tsbuildinfo`, caches de IDE e assets nativos copiados
  são gerados localmente.
- Migrations do Supabase já aplicadas são históricas e imutáveis.
- Não crie arquivos de plano ou relatório histórico no repositório. Registre
  decisões permanentes em `docs/`; use issues/tarefas para trabalho futuro.

## CI mobile

- Android: `.github/workflows/android.yml` roda em PR e manual (Node do
  `.nvmrc`, JDK 21, `build:mobile`, `cap sync android`, `assembleDebug
  testDebugUnitTest`) e publica o artifact `hypou-debug-apk` por 7 dias.
  `google-services.json` é opcional; sem ele o APK de CI não tem push.
  Assinatura de release usará os secrets `HYPOU_KEYSTORE_BASE64`,
  `HYPOU_KEYSTORE_PASSWORD`, `HYPOU_KEY_ALIAS` e `HYPOU_KEY_PASSWORD`.
- iOS: Xcode Cloud executa `ios/App/ci_scripts/ci_post_clone.sh` (Node 22 via
  Homebrew, `npm ci`, `build:mobile`, `mobile:sync-ios`). O projeto usa SPM,
  sem CocoaPods. Não use `npx cap sync ios`: ele regenera
  `CapApp-SPM/Package.swift` sem o GoogleSignIn. O workflow do Xcode Cloud
  precisa das variáveis `VITE_GOOGLE_*`.

### Testes locais com pouca memória

- Uma plataforma por vez. Antes de iniciar emulador ou simulador,
  `memory_pressure -Q` deve mostrar ≥25% livre.
- Android: somente o AVD `Hypou_QA_Lite_API_36`, com `-no-window
  -no-boot-anim -no-audio -no-snapshot-save -gpu host`. Rode
  `./gradlew --stop` após builds locais.
- iOS: `xcrun simctl boot` sem abrir o Simulator.app, `xcodebuild -jobs 2` e
  DerivedData em `/Volumes/ADATA SC735`. Ao final, `xcrun simctl shutdown all`.

Leia o `AGENTS.md` do diretório que estiver alterando para regras locais.
