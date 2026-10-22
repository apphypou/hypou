# Validação de acabamento do app nativo

Este roteiro valida o acabamento que depende de uso real. Execute em um iPhone fisico e registre captura de tela ou gravacao curta para cada resultado.

## Criterios gerais

- Todos os controles interativos devem ter area de toque de pelo menos 44 x 44 px.
- Textos informativos devem permanecer legiveis sem ampliar a tela.
- O fundo cinza-escuro deve permanecer predominante; ciano identifica a acao principal e rosa sinaliza marca, novidade ou chamada.
- Com `Reducao de Movimento` ativada no iOS, transicoes nao podem impedir a conclusao de uma acao.
- Cards de conteúdo devem ter superfície neutra, sem brilho ou borda colorida por estado.
- Campos e ações principais usam altura mínima de 48 px; metadados não ficam abaixo de 12 px.
- Login, cadastro e onboarding devem permanecer inalterados em revisões das telas internas.

## Fluxos para validar

### Explorar e itens salvos

1. Salvar e remover um item pelo icone de bandeira.
2. Abrir `Perfil > Itens salvos` e confirmar que a lista e atualizada sem recarregar.
3. Fechar e reabrir o app; confirmar que os itens salvos persistem.

### Propostas

1. Abrir Todos, Recebidas, Enviadas e Canceladas; conferir a rolagem horizontal dos filtros.
2. Confirmar que os estados possuem texto claro, contraste suficiente e botoes faceis de tocar.
3. Abrir o detalhe de uma proposta e voltar usando o botao no canto superior esquerdo.
4. Confirmar perfil e estado no cabeçalho, produto abaixo e chat com espaço próprio. Negociação usa ciano, cancelamento/recusa rosa e conclusão verde.

### Perfil e desejos

1. Conferir avatar com foto e com falha de carregamento: as iniciais devem continuar visíveis.
2. Conferir nomes longos e ações de editar/excluir item sem sobreposição.
3. Abrir o formulário de desejo, focar os campos e verificar rolagem com teclado aberto.
4. Conferir que desejos pausados mantêm texto legível e estado explícito.

### Conversa

1. Enviar texto, foto, video e audio quando disponivel.
2. Confirmar que anexar, enviar e reproduzir audio sao confortaveis de tocar em uma mao.
3. Verificar uma conversa nova, arquivada e uma troca concluida.

### Cadastro de item

1. Cadastrar usando camera e galeria.
2. Conferir se a orientacao de fotos continua visivel antes de escolher as imagens.
3. Validar com foto clara e foto escura que o conteudo e reconhecivel e o formulario continua utilizavel com teclado aberto.

### Chamadas e notificacoes

1. Com dois aparelhos, testar chamada com destinatario no app, em segundo plano, bloqueado e encerrado.
2. Quando o destinatario estiver indisponivel, a chamada deve encerrar e apenas uma notificacao de chamada perdida deve mencionar quem ligou.
3. Quando atendida, nenhuma notificacao de chamada perdida deve ser criada.

## Registro de resultado

Para cada falha, registrar aparelho e versao do iOS, estado do app, passos exatos, resultado esperado, resultado observado e evidencia visual. Bloqueadores de fluxo principal devem ser corrigidos antes de avaliar a nota final de design.
