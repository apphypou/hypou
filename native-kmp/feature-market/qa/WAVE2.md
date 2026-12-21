# A4 Mercado · paginação e retomada
Branch de trabalho separada de `fb2ffc6ba1468ba6838f1375c9ee5cfa6f31175f`. Não toca o servidor, o app legado ou a produção.

**Contrato do app de referência:** `src/services/matchService.ts` (31 linhas para expor 30, cursor composto created_at/id, escopo e recibo de oferta), `src/lib/writeAttempt.ts` e `src/pages/NovoItem.tsx` (ID persistido e retomada de mídia/moderação) no commit `839519f793dbe1bbe12760b76f4c18b2fba9138f`.

- `tradePage(before,scope)` mantém autorização por participante, ordena por created_at/id, expõe 30 + próximo cursor. O método `trades()` preexistente lê as páginas até acabar e deduplica por UUID. Para feeds muito grandes, prefira a API incremental no host; a tela atual agrega todas as páginas.
- `DurableMarketplace` só grava em rede após `save`, `submit` ou confirmação de **Retomar**. Abrir a lista de tentativas não reenvia. A interface deve ser composta com `AndroidMarketSession` ou `MarketDeviceSession` e transporte autenticado. Checkpoints persistem no diretório privado sem backup por conta; o arquivo de foto imutável é separado. iOS solicita proteção completa do sistema. Não gravamos URL/token de sessão.
- Recriar o formulário da mesma oferta não cria outra submissão incerta: a chave canônica é por conta, alvo, valor e pares ordenados (item, quantidade). Consulta-se o recibo antes de tentar novamente; se indisponível, não se cria outra proposta. Retentativas de foto verificam o registro ou o objeto existente; uma moderação já confirmada não é reenviada.
- Um comprovante fica visível até **Limpar**, para sobreviver a uma interrupção entre a confirmação do servidor e a UI. Após limpar, um novo pedido intencional pode usar outro ID. Sessões antigas devem ser desligadas ao trocar conta. O coordenador serializa gravações no app; o backend ainda precisa garantir a idempotência entre instalações e a autoridade RLS.
- Renomeação atômica local foi exercitada em reinício abrupto de **processo**; não há alegação de recuperação de perda física de energia ou desinstalação. Não há promessa de envio em segundo plano.

## Prova
Usa o classpath fixado em `EVIDENCE.md`. Executado no Linux/JDK 21 contra as fontes de commonMain/commonTest e o **mesmo** MarketFileStore JVM usado no Android:
```sh
cd native-kmp/feature-market
bash qa/jvm-market-wave2.sh "/caminho/absoluto/jars/*"
```
```text
JUnit version 4.13.2
...................
OK (19 tests)
Disk checkpoint committed. Simulating process death.
PASS: second JVM restored both attempts from disk, no automatic network; recovered one offer receipt, uploaded explicitly once, and removed acknowledged private files.
```
O primeiro processo sai via `Runtime.halt(86)` após gravar as tentativas, **sem retornar o comprovante à aplicação**; o segundo é um novo JVM com o mesmo diretório temporário e exclusivamente transporte falso. Há testes separados que interrompem após a gravação da foto e a perda de resposta da moderação; o reenvio recupera sem repetir dados ou moderação confirmados. Casos 30/31, timestamp empatado, filtro por participante, cursor que não avança, recusa definitiva, falha de armazenamento e isolamento entre contas também são cobertos.

Swift iOS foi analisado pelo parser (não SDK/typecheck/link). Ainda faltam integração de autenticação e uma homologação sem dados reais do ciclo de rede, picker físico, arquivo protegido com dispositivo bloqueado, retomada de UI sob pressão de memória e teste de Android/Apple em dispositivo. Não há alegação de publicação.
