# Conta nativa no host iOS

O app de demonstração continua offline. Em homologação, a mesma sessão verificada fornece os serviços de interesses, bloqueios, avatar e preferência de lembrete; Apple e Google continuam sem botão até as respectivas credenciais, entitlements, SDKs e dispositivos serem verificados. Nunca colocar chave secreta ou service_role no cliente.

O recebimento de links está **desligado por padrão**. Primeiro configure UM Supabase de teste com os três redirects exatos listados em feature-account/STAGING-CALLBACKS.md e o modelo de e-mail correspondente. No build Debug local configure o host com o seu hostname e chave publicável, depois defina `HYPOU_PREVIEW_INFO_PLIST=Info-PreviewLinks.plist`. Release usa Info.plist incondicionalmente e não registra o esquema. A versão Capacitor conserva `hypou://`. Nenhuma configuração hospedada foi alterada.

Um URL recebido só é encaminhado pelo host se passar pela validação do bridge. O slot é efêmero em memória e tem um consumidor: AccountScreen aguarda a restauração inicial, limpa-o e valida o código com o PKCE do ambiente. Isso não depende de Apple/Google login. O verificador fica em item de Keychain separado da sessão; o app não persiste nem registra URL/código. O objetivo no Mac é verificar abertura a frio e a quente nas abas Explorar/Perfil, retorno enquanto a restauração está em andamento, repetição do link e troca de conta. Não usar produção para estes testes.

### Login social em homologação (opt-in Debug)

Os fluxos de e-mail continuam independentes. No target **de homologação** com o backend de teste ativo, adicione somente a condição Swift do provedor preparado em `SWIFT_ACTIVE_COMPILATION_CONDITIONS` preservando `$(inherited) DEBUG`. O build padrão, fixtures e Release não devem expor os botões.

* **Apple**: `HYPOU_STAGING_APPLE_LOGIN`; requer a capability Sign in with Apple, assinatura compatível com o bundle de homologação e o audience autorizado no Supabase de teste. A condição de compilação não comprova essas permissões.
* **Google**: `HYPOU_STAGING_GOOGLE_LOGIN`; vincule a versão do GoogleSignIn-iOS que suporta a sobrecarga com `nonce` e configure os IDs **públicos** `GIDClientID` (iOS) e `GIDServerClientID` (backend, distinto), com o esquema invertido do ID iOS em `CFBundleURLTypes`. A referência de configuração é https://developers.google.com/identity/sign-in/ios/start-integrating . Ausência de SDK, IDs ou esquema mantém o botão oculto. O retorno só chega ao SDK durante uma autorização iniciada na mesma cena.

Validação com contas de teste: cancelar sem criar sessão; login e reabertura; mudança de tela durante a autorização; no reconsentimento Apple, voltar/trocar de conta não pode concluir uma exclusão antiga. Não testar exclusões em contas reais. IDs, chaves privadas e credenciais de produção não fazem parte desta alteração.

### Compilação isolada do SDK Google

O projeto Xcode principal permanece sem dependências de rede. A versão fixada para o piloto separado é [GoogleSignIn-iOS 10.1.0](https://github.com/google/GoogleSignIn-iOS/releases/tag/10.1.0), que contém a API de nonce e suporta iOS 15. O gerador usa somente os arquivos públicos do projeto existente e cria um projeto irmão ignorado pelo Git; não adiciona credenciais, não habilita nenhum login, não resolve pacotes e não mexe em assinatura.

A partir de `native-kmp/iosApp`, em Mac com Xcode:
```sh
python3 qa/test-google-staging-project.py
python3 qa/google-staging-project.py --create
xcodebuild -resolvePackageDependencies -project HypouKMP-GoogleStaging.xcodeproj -scheme HypouKMP
python3 qa/google-staging-project.py --check-lock HypouKMP-GoogleStaging.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved
```

Reveja todas as origens e revisões transitivas do arquivo resolvido antes de compilar. O verificador fixa identidade, origem oficial e commit da dependência direta; não certifica nenhuma dependência transitiva. Preserve o arquivo resolvido revisado para uma compilação reproduzível. Exercite a API do SDK em um build Debug **sem staging e sem login**:
```sh
xcodebuild -project HypouKMP-GoogleStaging.xcodeproj -scheme HypouKMP \
  -configuration Debug -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  -disableAutomaticPackageResolution -derivedDataPath ../build/google-sdk-simulator \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
  HYPOU_STAGING_ENABLED=NO HYPOU_STAGING_PUSH_ENABLED=NO HYPOU_STAGING_HOST= HYPOU_STAGING_PUBLIC_KEY= \
  HYPOU_PREVIEW_INFO_PLIST=Info.plist build
```
A flag de compilação `HYPOU_GOOGLE_SDK_LINKED` impede sucesso silencioso se o módulo não estiver vinculado. A flag de login `HYPOU_STAGING_GOOGLE_LOGIN` não é adicionada pelo gerador.

Para a validação futura explicitamente autorizada em homologação, configure uma cópia local de `Info.plist` ou `Info-PreviewLinks.plist` chamada `Info-GoogleStaging.local.plist`, preservando suas chaves e esquemas. Adicione os dois IDs públicos distintos e o esquema reverso do Google, conforme explicado acima. Somente nessa rodada use `HYPOU_PREVIEW_INFO_PLIST=Info-GoogleStaging.local.plist` e acrescente `HYPOU_STAGING_GOOGLE_LOGIN` às condições Swift Debug do projeto separado, preservando as demais condições. Não adicione arquivos locais, IDs, chave secreta, credenciais ou assinatura ao Git. Confirme antes que origem, bundle e audience são do ambiente de teste. Este procedimento prepara a integração; não comprova login, retorno do provedor, contratação de credenciais, assinatura nem backend.
