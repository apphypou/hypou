# Paridade do Mercado: edição, mídia e integração A1
Esta onda estende `60a441cc3eab7a84de001daabcce4d21a08dc966` em branch separada. O adaptador foi compilado contra as fontes **reais** de `Api.kt` e `KtorApiTransport.kt` de A1 `491c56618cc83ce95ff773be1010b4076c32ec88` (blobs `df5e149` e `2241206`). Nenhuma URL de produção, conta, foto ou banco real foi usado.

## O que mudou ao comparar com o legado `839519f`
| Comportamento original | Diferença no primeiro port | Correção nesta onda |
|---|---|---|
| EditarItem / itemService: salvar só campos alterados; estoque não pode ficar abaixo do reservado | PATCH completo colocava todo ajuste em moderação | Baseline carregada, leitura do dono antes do PATCH, conflitos explícitos e updates parciais. Ajustar exclusivamente estoque de anúncio ativo não envia dados a IA. |
| Upload de substitutas, depois remoção na confirmação de Salvar | O seletor guardava novas fotos, mas não removia as existentes | Remoção só no rascunho até salvar, registro da nova foto antes de qualquer DELETE; remoção por id de imagem **e** item. Se resposta se perder, a leitura do item do dono confirma ausência. Não apagamos objetos do bucket diretamente nem a última foto se outra edição interferir. |
| Mídia editável privada/signed URLs | Só placeholder para foto existente | Registro no item do dono, validação da origem/pasta de mídia, assinatura em lote por 600 segundos; URLs só em memória. Prévia e remoção nas duas UIs. |
| matchService: propostas podem incluir vários itens, várias unidades e dinheiro de um lado específico | Só apareciam dois nomes e um valor em dinheiro podia parecer um item | Busca em lote em match_items pelos 30 IDs da página, quantidade por lado, identificação do pagador e formatação em centavos sem ponto flutuante. |
| Sessão atual é exigida para Supabase; JPEG não é JSON | Transporte era só uma interface para injetar | MarketConnection usa o mesmo provedor de token atual e a mesma origem HTTPS do transporte A1 para REST, RPC, Functions e upload bruto. Caminho binário é montado exclusivamente de UUID de dono/item/foto. Não redireciona, não usa upsert, não coloca credenciais no rascunho. Nenhum envio automático no start. |

A composição autenticada deve fornecer a origem explicitamente, chave pública opcional e token provider de uma conta, um engine de app e armazenamento privado. Fechar a conexão na troca de conta. `MarketConnectionFactory` permite reutilizar o mesmo ponto de composição com os hosts Android/Swift. As telas sem argumentos continuam demonstrações locais identificadas como tal.

**Swift:** nesta branch, `native-ios/Features/Market/Sources/HypouMarket/Market.swift` e `MarketViews.swift` substituem os arquivos homônimos do checkpoint Swift `6168ad1` ao integrar. Todos os demais arquivos desse pacote permanecem necessários.

## Gate reproduzível
```sh
cd native-kmp/feature-market
bash qa/jvm-market-wave3.sh "/jars/resolvidos/*" ../shared/src/commonMain/kotlin/app/hypou/shared
```
Kotlin 2.2.20, JDK 21, JUnit 4.13.2, Ktor Core **e MockEngine JVM** 3.2.3 com dependências transitivas, kotlinx-coroutines-core 1.10.2 e serialization-json/core 1.9.0. O motor em processo executa as duas implementações reais de cliente; confere origem, autorização, chave pública de exemplo, bytes JPEG e ordem das requisições. Outros casos cobrem sessão ausente, bloqueio de sobrescrita de cabeçalhos, tentativa de outra pasta, redirecionamento HTTP, preço/estoque, resposta perdida, edição concorrente e combos de proposta.

Resultado: **31 testes JVM aprovados** + retomada após `Runtime.halt(86)` em dois processos. As fontes Swift da ponte e do editor passaram no parser para arm64-apple-ios15; os 8 XCTest do pacote original também passaram no Linux com os dois overlays. Isso **não** é typecheck iOS, compilação Compose, screenshot, vídeo, distribuição nem prova de homologação. Restam, entre outros: testar em aparelhos/SDKs com permissões reais, conectar a composição logada do app, validar RLS em homologação isolada, oferta/detalhes completos de perfis e chamadas complexas, recorte e vídeo com remoção/substituição atômica.
