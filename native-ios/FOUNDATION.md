# Hypou nativo · fundação iOS
Base de paridade: `839519f793dbe1bbe12760b76f4c18b2fba9138f`, não o código confirmado do TestFlight 79. O app Capacitor em `ios/` continua intacto. Este destino de desenvolvimento não substitui o bundle de produção.

**Contrato dos módulos.** `native-ios/` é um pacote SwiftPM local, produtos `HypouCore` e `HypouDesign`. Features independentes: `Features/{Account,Explore,Market,Comms}`, produtos `Hypou{Account,Explore,Market,Comms}`; um pacote de feature pode declarar `.package(path: "../..")` e referenciar `.product(name: "HypouCore", package:"native-ios")`. Não colocar a feature no manifesto da fundação: criaria dependência circular. O *app*, não o core, liga os produtos. A fundação isolada mostra uma mensagem honesta de integração pendente. Fixtures são para smoke interno explicitamente identificado, nunca substituir serviços reais silenciosamente.

**Navegação.** `HypouTabs` mantém a identidade das quatro abas (Explorar, Trocas, Chat, Perfil). `HypouRoute` declara os destinos de conteúdo suportados; autenticação/callback é responsabilidade de Account, chamadas em tempo real são de Comms. Nenhuma URL arbitrária abre WebView. Ao integrar o app, conectar seleção do tab, destino por ID, eventos de sessão, retorno a anúncios e retomada do link pendente. Ao mudar de conta, reiniciar o estado privado das views e os caches de todos os serviços. O cache com lease rejeita respostas atrasadas de sessões anteriores.

**Transporte.** Injetar origem HTTPS e chave pública do projeto via configuração local. Sessão/invalidação controladas por Account. O cliente usa sessão efêmera sem cookies/cache persistente, rejeita redirects e erros HTTP e não tenta repetir mutações. Não usar service-role ou gravar bearer/refresh em UserDefaults. Não publicar credenciais neste diretório.

**Validação local** (sem credenciais, dados reais ou distribuição):
```sh
swift test --package-path native-ios
xcodebuild -project native-ios/HypouNative.xcodeproj -scheme HypouNative -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```
O primeiro testa modelo de navegação, transporte e isolamento de sessão; em Linux, SwiftUI fica excluído. O segundo precisa de macOS + Xcode/SDK, comprova compilação iOS mas não paridade, VoiceOver, UI ou hardware. Com Xcode 26 e iOS 26 o componente de chrome usa Liquid Glass; em iOS 15+ usa material e respeita Reduzir Transparência. Nenhum entitlement, perfil de produção ou App Store Connect é necessário para o simulador.
