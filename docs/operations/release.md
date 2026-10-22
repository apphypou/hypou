# Release

Use uma cópia de trabalho limpa e um commit identificável. Estes comandos
validam; publicação e upload exigem autorização explícita.

```bash
npm run release:status
npm run release -- web --check
npm run release -- ios --check
npm run release -- android --check
```

## Web e painel

O site público e o painel são publicados juntos pela Vercel. Envie uma branch,
valide a preview em `/teste` e `/admin`, e só então promova a preview aprovada.
Use o rollback da Vercel se necessário.

## TestFlight

```bash
npm run release:ios
```

O envio requer `APP_STORE_CONNECT_API_KEY_ID`,
`APP_STORE_CONNECT_ISSUER_ID` e `APP_STORE_CONNECT_API_KEY_CONTENT` fora do
Git, além de:

```bash
npm run release -- ios --publish --confirm-testflight
```

Antes do archive, rode no Simulator e valide login, feed, proposta, chat, perfil
e permissões em um aparelho físico.

## Android

```bash
npm run release:android
```

Google Play exige AAB assinado, Play App Signing, uma conta de serviço e o
`google-services.json` oficial mantido fora do Git. Nunca publique APK de debug.
Use [o checklist móvel](../qa/mobile-smoke.md) antes de teste interno.

## Preparar App Store sem enviar

Em um checkout limpo com commit identificável, Node 22, assinatura configurada
fora do Git e pelo menos 15 GB livres no volume de build:

```bash
npm run ios:appstore:prepare
```

O comando executa preflight, verifica o backend, gera os assets nativos, cria
um archive Release e exporta `build/appstore-N/HYPOU.ipa`. O arquivo
`artifact.json` registra commit, build e SHA-256. Não faz upload nem submissão.
O número de build deve ser único. Preserve archives já gerados.
O manifesto próprio declara o uso de preferências locais; os manifests dos
SDKs também devem permanecer no pacote. Mantenha o destino de exportação
`export` e a distribuição externa habilitada.

Os textos em `fastlane/metadata/pt-BR` são a fonte para descrição, subtítulo,
palavras-chave e texto promocional. Antes de submeter, confira no App Store
Connect a política de privacidade acessível por URL, suporte, classificação
etária, respostas de privacidade, contato de revisão e conta de demonstração.
A política dentro do app não substitui a URL exigida pela loja. A preparação do
app não autoriza publicação de um site. Capturas devem mostrar a versão atual,
sem dados pessoais de usuários, nos tamanhos exigidos para iPhone e iPad.

Referências: [privacidade](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy/)
e [capturas](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/).

## Mídias e exclusão de conta

Antes de aplicar a migration de mídias privadas, implante `item-media` e
`moderate-item`. O gateway só entrega objetos vinculados a anúncios ativos;
o autor recebe prévias autenticadas. Não torne os buckets públicos para
resolver erros de imagem. O contrato usa URLs estáveis e autorizações curtas.
Depois da implantação, valide anúncio ativo, acesso público direto negado,
mídia pendente negada e prévia autenticada do autor.

Antes de distribuir um cliente que usa `?variant=full|medium|thumb|blur`,
implante a versão de `item-media` que reconhece esses presets. O gateway mantém
a mesma verificação de acesso e assina a transformação por 120 segundos;
URLs sem variante continuam compatíveis com clientes anteriores. Confira que
`blur` entrega uma imagem reduzida e que variantes inválidas ou mídias não
públicas retornam 404. Não reverta esse suporte enquanto houver clientes
distribuídos que dependem das variantes.

A análise automática de vídeo usa somente a miniatura. Nunca passe o vídeo
para a IA. Textos públicos descrevem serviços de IA sem fornecedores.

A exclusão autenticada funciona também fora do iOS. Se não houver um código
Apple revogável, o app explica a revogação manual após a solicitação; nunca
informe que a autorização Apple foi revogada sem confirmação.
