# Conta nativa no host iOS

O app de demonstração continua offline. Em homologação, a mesma sessão verificada fornece os serviços de interesses, bloqueios, avatar e preferência de lembrete; Apple e Google continuam sem botão até as respectivas credenciais, entitlements, SDKs e dispositivos serem verificados. Nunca colocar chave secreta ou service_role no cliente.

O recebimento de links está **desligado por padrão**. Primeiro configure UM Supabase de teste com os três redirects exatos listados em feature-account/STAGING-CALLBACKS.md e o modelo de e-mail correspondente. No build Debug local configure o host com o seu hostname e chave publicável, depois defina `HYPOU_PREVIEW_INFO_PLIST=Info-PreviewLinks.plist`. Release usa Info.plist incondicionalmente e não registra o esquema. A versão Capacitor conserva `hypou://`. Nenhuma configuração hospedada foi alterada.

Um URL recebido só é encaminhado pelo host se passar pela validação do bridge. O slot é efêmero em memória e tem um consumidor: AccountScreen aguarda a restauração inicial, limpa-o e valida o código com o PKCE do ambiente. Isso não depende de Apple/Google login. O verificador fica em item de Keychain separado da sessão; o app não persiste nem registra URL/código. O objetivo no Mac é verificar abertura a frio e a quente nas abas Explorar/Perfil, retorno enquanto a restauração está em andamento, repetição do link e troca de conta. Não usar produção para estes testes.

### Login social em homologação (opt-in Debug)

Os fluxos de e-mail continuam independentes. No target **de homologação** com o backend de teste ativo, adicione somente a condição Swift do provedor preparado em `SWIFT_ACTIVE_COMPILATION_CONDITIONS` preservando `$(inherited) DEBUG`. O build padrão, fixtures e Release não devem expor os botões.

* **Apple**: `HYPOU_STAGING_APPLE_LOGIN`; requer a capability Sign in with Apple, assinatura compatível com o bundle de homologação e o audience autorizado no Supabase de teste. A condição de compilação não comprova essas permissões.
* **Google**: `HYPOU_STAGING_GOOGLE_LOGIN`; vincule a versão do GoogleSignIn-iOS que suporta a sobrecarga com `nonce` e configure os IDs **públicos** `GIDClientID` (iOS) e `GIDServerClientID` (backend, distinto), com o esquema invertido do ID iOS em `CFBundleURLTypes`. A referência de configuração é https://developers.google.com/identity/sign-in/ios/start-integrating . Ausência de SDK, IDs ou esquema mantém o botão oculto. O retorno só chega ao SDK durante uma autorização iniciada na mesma cena.

Validação com contas de teste: cancelar sem criar sessão; login e reabertura; mudança de tela durante a autorização; no reconsentimento Apple, voltar/trocar de conta não pode concluir uma exclusão antiga. Não testar exclusões em contas reais. IDs, chaves privadas e credenciais de produção não fazem parte desta alteração.
