# Rotas e superfícies

| Superfície | Acesso | Rotas |
| --- | --- | --- |
| Site institucional | Público | `/`, `/baixar`, `/teste`, `/termos`, `/privacidade`, `/excluir-conta` |
| Painel administrativo | Login administrativo separado | `/admin`, `/admin/login` |
| Aplicativo | Apenas Capacitor iOS/Android | rotas de autenticação, itens, trocas e chat |

No navegador, qualquer rota que não seja administrativa deve permanecer no site
público. O shell Capacitor carrega as rotas do aplicativo e não inclui o painel
administrativo no build móvel.

Alterações nesta separação exigem teste de `src/lib/domainRouting.ts`, build web
e build móvel.

O site de download usa as URLs de `src/config/storeLinks.ts`. Enquanto a versão
Android aguarda publicação, seu CTA identifica “em breve” e leva ao cadastro
de interesse em `/teste`; a App Store usa o endereço público do aplicativo.

As páginas públicas compartilham cabeçalho e rodapé. O conteúdo jurídico usa o
layout institucional na web e mantém o shell nativo dentro do Capacitor. O cadastro
Android preserva o RPC e o consentimento; visitantes de iPhone seguem para a loja.
