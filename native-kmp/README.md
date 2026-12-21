# Hypou · clientes nativos e regras compartilhadas

Projeto paralelo à versão distribuída, sem mudança no backend, em `android/`, `ios/`, produção ou signing. Base histórica de produto: `839519f793dbe1bbe12760b76f4c18b2fba9138f` (não é evidência de paridade com TestFlight 79).

- `:shared`: contratos Kotlin, política de sessão, navegação, cache por identidade e transporte JSON HTTPS Ktor. `ApiTransport` aceita segmentos de caminho e query separados; não envia bearer para redirecionamentos. Transporte binário para mídia, OAuth/Keychain, VoIP e push exigem integrações próprias.
- `:feature-{account,explore,market,comms}`: cada feature é dona de `src/commonMain`, `src/commonTest`, `src/androidMain`, `src/iosMain`. API independente de UI e de outras features. Os arquivos de build estão centralizados neste checkpoint; a funcionalidade está nos respectivos commits de feature, não em cópias neste diretório.
- `:bridge`: framework estático iOS `HypouShared`, exporta os cinco módulos diretamente (sem ciclos).
- `androidApp`: Jetpack Compose e Material 3; `iosApp`: SwiftUI. Ambos usam as abas definidas pelo módulo comum. Os shells isolados explicitam integrações pendentes. Em homologação, rotular fixtures como demonstração e usar dependências reais somente com configuração aprovada. Não distribuir a build de demonstração.

**Validação**, a partir deste diretório:
```sh
# JDK 17+; só JVM, sem SDK Android e sem ferramentas Apple
./gradlew -PjvmOnly=true :shared:jvmTest :feature-account:jvmTest :feature-explore:jvmTest :feature-market:jvmTest :feature-comms:jvmTest
# Com Android SDK 35 e licenças locais já aceitas
./gradlew :androidApp:assembleDebug
# Em Mac Apple Silicon com Xcode compatível e JDK; não distribui
xcodebuild -project iosApp/HypouKMP.xcodeproj -scheme HypouKMP -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```
Gate JVM não compila SwiftUI, Compose Android, engines nativos, PHPicker ou Keychain. Resultado NO-SOURCE de uma feature não é teste aprovado. Exigir testes executados e simulador/dispositivo para liberar funcionalidades. A fundação não declara um SLA, paridade de loja nem validação em dispositivos.

**Versões fixadas**: Kotlin 2.2.20, Gradle 8.11.1 (SHA-256 da distribuição validado pelo Wrapper), AGP 8.7.3, Ktor 3.2.3, kotlinx.serialization 1.9.0, coroutines 1.10.2. Ver [matriz oficial Kotlin/KMP](https://kotlinlang.org/docs/multiplatform-compatibility-guide.html), [integração direta do Xcode](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html), [pipeline de engines Ktor](https://ktor.io/docs/client-engines.html), [AGP 8.7](https://developer.android.com/build/releases/past-releases/agp-8-7-0-release-notes).
