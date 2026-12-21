# Primeiro build iOS do Hypou sem Android SDK

Em um Mac com Xcode 26.0.x selecionado, runtime iOS Simulator instalado e JDK 17/21:

```sh
cd native-kmp
bash iosApp/check-on-mac.sh
# ou: xcrun simctl list devices available
# bash iosApp/check-on-mac.sh <UUID de um simulador existente>
```

A variante `-PiosOnly=true` é explícita: só carrega Kotlin Multiplatform/serialization e as seis bibliotecas do app. Declara iosArm64, iosSimulatorArm64 e iosX64, exportando as features no HypouShared estático. A fase Xcode também seleciona essa variante. Não carrega a aplicação de outra plataforma e não instala SDK adicional. Gradle pode baixar suas dependências oficiais na primeira execução. O Mac precisa do SDK Apple e do Xcode para compilar/linkar: o Kotlin/JVM local e o isim Linux **não provam** que o framework foi gerado. Não é lançamento nem distribuição e não usa CI.

Os testes de host abrem o modo offline com fixtures, não chamam contas reais. Registre os comandos, versão de Xcode e runtime, SHA e relatórios do build/test no primeiro Mac disponível. Quando não houver Mac, executar os gates independentes de funções compartilhadas e pilotos SwiftUI; não descrevê-los como um build oficial do app completo.
