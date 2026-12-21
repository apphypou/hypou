# Gate local: app iOS de verdade, sem assinar nem publicar

No Mac, abra um checkout limpo **desta branch de desenvolvimento**, com Xcode completo 26.x selecionado, um runtime de simulador iPhone instalado, JDK 17/21 e Python 3. Não abra a pasta Capacitor. O comando usa o projeto **native-kmp/iosApp/HypouKMP.xcodeproj**, a sua versão do SDK Apple e o wrapper Gradle do repositório. Não requer certificado, conta Apple, SDK Android, Xcode Cloud ou Actions. Dependências do Gradle/Kotlin podem precisar de internet na primeira execução; a aplicação **não** acessa a homologação. Se Xcode pedir a licença ou o runtime estiver ausente, resolva isso no Xcode antes de tentar.

```sh
cd native-kmp
bash iosApp/check-on-mac.sh                       # build; não executa testes
xcrun simctl list devices available                # escolha um simulador iPhone
bash iosApp/check-on-mac.sh <UDID_DO_SIMULADOR>    # build + 1 teste de UI offline
```

O segundo comando de build valida o UDID *antes* da compilação, não usa nem apaga dispositivo físico. A lane `-PiosOnly=true` não carrega AGP. Primeiro linka o framework estático `HypouShared` de **simulador** (arm64 no Mac Apple Silicon). A fase do Xcode incorpora o framework e o linker constrói o executável da aplicação; todos os paths SwiftPM locais devem permanecer com a topologia original da pasta `native-ios`. Copiar só os subpacotes Market/Comms para outra estrutura invalida `.package(path: "../..")` e **não** é um teste equivalente. Um Mac Intel depende de o seu conjunto Xcode + runtime ainda oferecer iOS Simulator x86_64.

Cada execução cria e exibe uma **nova** pasta temporária, com DerivedData isolado, logs locais e `Result.xcresult`. Um `receipt.json` novo só sai se os processos realmente concluírem e o verificador constatar:

- Git SHA e árvore limpa dos módulos; Xcode e SDK utilizados, arquitetura real no binário da app e framework, hashes SHA-256 de ambos;
- bundle de **iPhoneSimulator**, ID do Debug, sem endpoint, chave pública ou esquema de callback; manifesto `PrivacyInfo.xcprivacy` incluído e motivo UserDefaults presente;
- no modo de teste: exatamente 1 caso aprovado, 0 ignorados e 0 falhas no resumo do **xcresult novo**, após selecionar especificamente `HostSmokeTests/testOfflineTabsAndExplicitDemoEntry`. Valida tocar na entrada e nas quatro abas usando os dados de demonstração. Não inferir paridade de todas as telas.

**Em caso de falha:** a saída mostra a etapa (`preflight`, `framework`, `xcode`, `artifact`) e a pasta; nenhum recibo positivo é criado. Use primeiro o trecho de erro de `gradle.log` ou `xcode.log`. Prefira compartilhar inicialmente apenas `receipt.json`; logs completos e o xcresult podem conter caminhos privados do Mac. Não apague DerivedData global nem altere assinatura do app legado.

Este roteiro foi validado com `bash -n`, quatro testes Python sintéticos do leitor de resultados e rejeição de execução em Linux/UDID inválido. **Não registra execução no Mac por si só.** O .klib do Kotlin Native Linux, o piloto SwiftUI do isim, ou testes de Kotlin/JVM não substituem o linker Apple. Mesmo um recibo positivo de simulador não cobre iPhone físico, autenticação no servidor, câmera/microfone, notificações, chamadas, performance ou distribuição.

Referência: [Apple, executar testes e interpretar resultados](https://developer.apple.com/documentation/xcode/running-tests-and-interpreting-results), [xcresulttool no Xcode 16.3](https://developer.apple.com/documentation/xcode-release-notes/xcode-16_3-release-notes).
