# Próxima candidata integrada (iOS)

Base `cacae48ae18a0d7139055fd1af4632f9d5d37563`. Esta onda preserva o componente nativo de abas, o caminho de homologação, o app legado e o piloto sem rede. Sem alteração em fontes Android, backend ou automações.

- Conta `654f818d594c3d5bf17bcfe36dbcb45c483315d6`: fluxo de perfil, confirmações de saída e exclusão, cofre isolado por app/ambiente.
- Explorar `6e6e7f6b9c5e042bf2fd2a396e09690c59f9d4c7`: reconcilia IDs de favoritos atualizados em outra sessão, mantendo a proteção de troca de conta.
- Trocas `330e1cce5ba24599183e2ec9171e3597c82125a8`: componente nativo de revisão de proposta com confirmação explícita; pacote antigo permanece compatível. A avaliação real e sua integração HTTP não devem ser declaradas disponíveis até validar read/write e recibo em homologação.
- Conversas `f2ea8407586ca86df4c8d1ca92fe9eb06869d4c8`: respostas atrasadas deixam de ressuscitar telas, inbox observa eventos de sua conta e reconcilia exclusões, sem ativar voz/vídeo de serviço nem push.
- Recursos do app: motivo de UserDefaults do próprio app, descrição de gravação de mensagem de voz. Não substituem a auditoria de distribuição no arquivo Apple.

Os testes usam fixtures e mocks. **Não é um binário Apple**, não conecta usuários reais e não é publicação na loja.