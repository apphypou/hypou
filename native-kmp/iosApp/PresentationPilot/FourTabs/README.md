# Jornada integrada do Hypou no isim

Execute `bash run.sh` com **Swift 6.2.4, isim, clang/lld compatíveis, Python 3 e Pillow**. O piloto inicia na entrada real da demonstração e usa exatamente o mesmo `HypouTabShell` do host. Conta usa o formulário sem KMP; Explorar, Trocas e Chat recebem fixtures explícitas, reutilizando seus componentes SwiftUI de produção. Sem operações reais de rede, conta, login social, áudio ou câmera.

Duas verificações complementares:
1. O driver toca a interface, expõe um anúncio, abre Trocas, muda **Proposta** para **Negociação aceita**, abre uma chamada simulada em Chat, verifica a conta, digita um endereço fictício e volta ao mesmo anúncio. Cada resultado exige o conteúdo visível (nunca subárvore de aba oculta) e mudança de pixels. A imagem do detalhe no retorno deve coincidir com a original.
2. XCUITest navega na barra de abas e exige que estado e elementos corretos fiquem visíveis e tocáveis após cada ação. O isim expõe algumas linhas da Form como **Button**, mesmo quando a folha é Text. Não usar esse detalhe do simulador como prova de comportamento do VoiceOver no iPhone.

Durante o desenvolvimento, o piloto inicialmente mantinha estado no singleton `App` e não trocou de aba. A primeira versão do XCTest também procurava a linha de status como texto estático e falhou. Não foram removidas as ações: o estado do piloto passou à View, como no host, e a consulta usa a árvore de acessibilidade medida no runtime. A implementação nativa da barra de abas do produto não foi substituída.

O alvo é separado. Não existe substituto fictício de HypouShared. Este teste prova a navegação e interação das apresentações; não autenticação remota, KMP Apple, rede, permissões, vídeo/áudio ou app completo em dispositivo.