# Gate local: app iOS de verdade, sem assinar nem publicar

No Mac, abra um checkout limpo **desta branch de desenvolvimento**, com Xcode completo 26.x selecionado, um runtime de simulador iPhone iOS 26 ou mais recente instalado, JDK 17/21 e Python 3. Não abra a pasta Capacitor. Em um pacote J20 local, mantenha a árvore `source/native-kmp` e `source/native-ios` intacta em um novo repositório Git **isolado**, sem remoto; confira o manifesto SHA-256, crie o commit local e só então use o gate. Não copie para a árvore do Capacitor. O comando usa o projeto **native-kmp/iosApp/HypouKMP.xcodeproj**, a sua versão do SDK Apple e o wrapper Gradle do repositório. Não requer certificado, conta Apple, SDK Android, Xcode Cloud ou Actions. Dependências do Gradle/Kotlin podem precisar de internet na primeira execução; a aplicação **não** acessa a homologação. Se Xcode pedir a licença ou o runtime estiver ausente, resolva isso no Xcode antes de tentar.

```sh
cd native-kmp
bash iosApp/check-on-mac.sh                       # build; não executa testes
xcrun simctl list devices available                # escolha um simulador iPhone
bash iosApp/check-on-mac.sh <UDID_DO_SIMULADOR>    # build + 11 testes de UI offline
```

O segundo comando de build valida o UDID *antes* da compilação, não usa nem apaga dispositivo físico. A lane `-PiosOnly=true` não carrega AGP. Primeiro linka o framework estático `HypouShared` de **simulador** (arm64 no Mac Apple Silicon). A fase do Xcode incorpora o framework e o linker constrói o executável da aplicação; todos os paths SwiftPM locais devem permanecer com a topologia original da pasta `native-ios`. Copiar só os subpacotes Market/Comms para outra estrutura invalida `.package(path: "../..")` e **não** é um teste equivalente. Um Mac Intel depende de o seu conjunto Xcode + runtime ainda oferecer iOS Simulator x86_64.

Cada execução cria e exibe uma **nova** pasta temporária, com DerivedData isolado, logs locais e `Result.xcresult`. Um `receipt.json` novo só sai se os processos realmente concluírem e o verificador constatar:

- Git SHA e árvore limpa dos módulos; Xcode e SDK utilizados, arquitetura real no binário da app e framework, hashes SHA-256 de ambos;
- bundle de **iPhoneSimulator**, ID do Debug, sem endpoint, chave pública ou esquema de callback; manifesto `PrivacyInfo.xcprivacy` incluído e motivo UserDefaults presente;
- no modo de teste: exatamente 11 casos aprovados, 0 ignorados e 0 falhas no resumo do **xcresult novo**, após selecionar explicitamente os 11 métodos em `HostSmokeTests`. Cobre entrada, quatro abas, Explorar e estado vazio, OTP de cadastro/recuperação, cancelamentos em Configurações, segurança de senha, Apple indisponível, consentimento e envio local no Chat, cancelamento de proposta e rascunho inválido de anúncio. São fixtures offline, não paridade de todas as telas nem chamadas ao servidor.

**Em caso de falha:** a saída mostra a etapa (`preflight`, `framework`, `xcode`, `artifact`) e a pasta; nenhum recibo positivo é criado. Use primeiro o trecho de erro de `gradle.log` ou `xcode.log`. Prefira compartilhar inicialmente apenas `receipt.json`; logs completos e o xcresult podem conter caminhos privados do Mac. Não apague DerivedData global nem altere assinatura do app legado.

Este roteiro foi validado com `bash -n`, seis testes Python sintéticos do leitor de resultados e rejeição de execução em Linux/UDID inválido. **Não registra execução no Mac por si só.** O .klib do Kotlin Native Linux, o piloto SwiftUI do isim, ou testes de Kotlin/JVM não substituem o linker Apple. Mesmo um recibo positivo de simulador não cobre iPhone físico, autenticação no servidor, câmera/microfone, notificações, chamadas, performance ou distribuição.

Referência: [Apple, executar testes e interpretar resultados](https://developer.apple.com/documentation/xcode/running-tests-and-interpreting-results), [xcresulttool no Xcode 16.3](https://developer.apple.com/documentation/xcode-release-notes/xcode-16_3-release-notes).
