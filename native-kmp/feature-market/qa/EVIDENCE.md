# Mercado nativo — evidência reproduzível
Código KMP: `8da3f3a50eb79bf9e1c6030effc5d5f630053f44` (branch de trabalho); referência do app web `839519f793dbe1bbe12760b76f4c18b2fba9138f`. Não foi feito deploy.

## Execução (Linux / OpenJDK 21)
O teste usa os arquivos **inalterados** de commonMain e commonTest. Não usa mocks de UI, emulador, contas nem serviços remotos. O transporte do teste simula respostas HTTP incluindo a perda de um comprovante. Este é um gate Kotlin/JVM independente de Gradle, não um teste de integração de plataforma.

Dentro de `native-kmp/feature-market`, com os seguintes JARs do Maven Central em um diretório absoluto:

| Grupo | Artefatos / versão |
|---|---|
| org.jetbrains.kotlin | kotlin-compiler-embeddable, kotlin-stdlib, kotlin-script-runtime, kotlin-daemon-embeddable, kotlin-test e kotlin-test-junit: **2.2.20** |
| org.jetbrains.kotlin | kotlin-reflect: **1.6.10** |
| org.jetbrains.kotlinx | kotlinx-coroutines-core-jvm: **1.8.0** |
| org.jetbrains | annotations: **13.0** |
| junit / org.hamcrest | junit: **4.13.2**, hamcrest-core: **1.3** |

```sh
bash qa/jvm-market-check.sh "/caminho/absoluto/jars/*"
bash qa/jvm-market-check.sh "/caminho/absoluto/jars/*" --mutate
```

Execução de referência com compilador embeddable e JUnitCore:
```text
JUnit version 4.13.2
..........
Time: 0.053
OK (10 tests)
```
Abrange centavos BRL sem arredondamento, consentimento antes do transporte, estoque, limite/duplicação/quantidades de proposta, recuperação do comprovante sem segunda submissão, upload com identidade estável, verificação de existência remota e recusa de moderação sem foto, matriz de confirmação, revisão concorrente de desejo e preço indisponível.

**Contraprova independente do caminho feliz:** apenas em cópia temporária, `if(registered()) return` → `if(false) return`. Executar os mesmos dez testes:
```text
There was 1 failure:
1) registeredUploadsAreNeverReuploaded(app.hypou.market.MarketTest)
java.lang.AssertionError: Expected value to be false.
FAILURES!!!
Tests run: 10,  Failures: 1
```
Nenhum mutante foi integrado.

## Plataformas, composição e limites
- Checkpoint SwiftUI/PHPicker reutilizado pelo adaptador: `6168ad124c851b90466e77137dfa43bc883c9ac0`, 8 XCTest Linux sobre domínio/transporte. As fontes Swift e a ponte passaram por `swiftc -frontend -parse -target arm64-apple-ios15.0`, sem SDK: **não** prova compilação/link do framework Kotlin/Native, simulação ou dispositivo.
- O adaptador iOS depende do produto Swift `HypouMarket` e do umbrella KMP `HypouShared`. Ambos precisam estar na composição do app. Só a tela com aviso explícito de demonstração cria fixtures. Produção deve injetar `MarketRepository` com sessão, origem fixa, transporte autenticado e acesso privado aos bytes JPEG por ID. Não há upload automático até o usuário confirmar.
- O Compose e o picker Android são fontes nativas; build/instalação, EXIF/rotação e interação real ainda precisam de SDK/teste em aparelho. Nenhuma chamada Supabase real, checkout, credencial, distribuição ou alteração ao aplicativo legado.
- Os primeiros 30 matches são consultados. Mais páginas, apresentação detalhada de kits com múltiplos itens, vídeo, remoção de foto existente e retomada depois que o processo fecha permanecem escopo de paridade, não comprovado por este checkpoint.
