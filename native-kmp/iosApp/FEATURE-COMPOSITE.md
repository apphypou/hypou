# Insumos revisados da candidata iOS

Base `987f107b700ce55c5c1c81ddbab121520db7d107`; lane dedicada `e9666ab3d74295bbe2f0a42c2b48b2726844256b`. O alvo do app usa SwiftUI, Swift packages nativos para mídia e comércio, e o framework KMP HypouShared. A prévia de quatro abas é um projeto separado com dados sintéticos. Nenhum WebView ou runtime de JavaScript.

| Feature | Fonte imutável | Recorte |
| --- | --- | --- |
| Conta | 43900994bd3477e9bb6808a9066e857a2da33363 | domínio compartilhado, tela/formulários, adaptador social desabilitado sem configuração |
| Explorar | 86108ac708d892ca4a485380470ecd05ab861464 | leitura, compartilhamento e favoritos, folha nativa de anúncio |
| Trocas | 4bdbe32e9b488c89ab4409c7ea5d39d0ec237e27 | domínio + edição/fotos, apresentação da negociação e avaliação, pacote Swift de mercado |
| Chat | 1f6957ecb3aa7fa6c9814109a97e06956c26406c | contrato de sinalização, compositor, mídia, apresentação de chamada (nenhum provedor de vídeo habilitado) |

A sessão do host, o remetente, o vendedor e o participante seguem revalidados na interface com o backend. O piloto não representa validação de rede, de autenticação ou da integração de voz/vídeo. Até um build do Mac e um teste controlado, não considerar a candidata homologada em iPhone. Comando: `bash native-kmp/iosApp/check-on-mac.sh` no Mac. Na nuvem: `bash native-kmp/iosApp/PresentationPilot/FourTabs/run.sh`. Não usa GitHub Actions, contas reais, release, produção ou Android.
