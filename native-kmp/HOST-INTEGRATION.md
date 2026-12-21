# Homologação local · primeira composição

Apenas Debug exibe a demonstração, após consentimento explícito para usar dados de exemplo. Release não inicia os adaptadores e não oferece conta real. Nesta composição não há backend conectado, Apple/Google login, distribuição ou paridade de matches. Abrir Perfil mostra a prévia sem conexão (não autentica). Trocas demonstra o fluxo de anúncios/propostas, não uma lista real de matches. Não enviar à loja.

| Fonte | Escopo importado |
|---|---|
| KMP 491c56618cc83ce95ff773be1010b4076c32ec88 | Fundação/gradle |
| Account 2424790abb1c24f1139ff1a65e0309810312fd96 | feature-account e adaptador iOS |
| Explore ccc46420c3be3aa1d7b925b480db3d9976d15210 | feature-explore e adaptador iOS |
| Market 60a441cc3eab7a84de001daabcce4d21a08dc966 | onda 2 completa, sem alteração da branch de integração |
| Comms 344494304e7fa7f31da19fedd658904b3d1fa9c7 | apenas feature-comms, adaptador iOS e pacote Swift Comms (não importamos o protótipo Explore de sua árvore) |
| Swift 13206514a48e29ad3c436f3794343b968e278215 / 6168ad124c851b90466e77137dfa43bc883c9ac0 | pacotes Swift Foundation/Design e Market que os adaptadores requerem |

Pendências de gate: compilar grafo completo, instalar Android debug e executar jornada básica; compilar framework/SwiftUI com Xcode e realizar a mesma jornada no iOS. A ação Propor no Explorar só deve abrir a proposta ao ligar a seleção real e o serviço; não fingir envio de proposta. Repetir testes de sair/trocar de conta em staging antes de adicionar sessão real.
