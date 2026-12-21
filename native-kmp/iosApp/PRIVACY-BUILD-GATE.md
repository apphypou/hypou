# Manifesto e gravação na prévia iOS

O app grava no UserDefaults apenas a preferência de lembrete e a referência de rascunho do seu próprio ambiente. Para esse uso próprio inclui `NSPrivacyAccessedAPICategoryUserDefaults` / `CA92.1`. Não usar este documento como declaração completa de dados coletados; ele não inventa respostas para App Store Connect nem descreve os SDKs de terceiros. O cofre da sessão usa Keychain e não UserDefaults.

A mensagem da permissão de microfone é específica de mensagens de voz. A gravação continua dependendo de toque explícito, permissão do iOS e seletores da sessão. Obter permissão não envia a gravação nem liga chamadas de áudio/vídeo. Fotos usam o seletor de fotos; não adicionamos permissões genéricas de biblioteca ou câmera.

No primeiro archive de homologação no Mac: confirmar `PrivacyInfo.xcprivacy` na raiz do .app e inspecionar o relatório de privacidade de Xcode, abrangendo framework KMP e pacotes Swift realmente ligados. Conferir motivos de APIs usadas, descrições e políticas do app antes de distribuir. Com histórico físico de permissões limpo, testar negar/autorizar mensagens de voz sem nunca iniciar o microfone na abertura. Não publicar nem assinar nesta etapa.

Referências: [Apple: motivos de uso](https://developer.apple.com/documentation/bundleresources/app-privacy-configuration/nsprivacyaccessedapitypes/nsprivacyaccessedapitypereasons), [Apple: permissão de gravação](https://developer.apple.com/documentation/avfaudio/avaudiosession/requestrecordpermission(_:)), [Kotlin: revisão do manifesto de bibliotecas](https://kotlinlang.org/docs/multiplatform/multiplatform-privacy-manifest.html).
