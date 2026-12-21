# Prévia isolada do iOS

O app e este piloto reutilizam **o mesmo** HypouPreviewWelcome.swift. O piloto tem exatamente duas fontes: essa folha SwiftUI e WelcomePilot.swift; não inclui KMP, Keychain, credenciais ou rede. A interação esperada é tocar “Abrir demonstração” e ler “Demonstração aberta”.

Ao compilar para o runtime limpo, definir `-D HYPOU_CLEANROOM`. Esse define direciona **somente o estilo** à aparência opaca do iOS 15. Um resultado com ele não valida Liquid Glass nem a toolchain Apple. O alvo real não define essa opção: no iOS 26, usa `.glassProminent` salvo com Reduzir Transparência. Versões anteriores usam botão nativo sem vidro. A tab bar real continua a do sistema.

Gate Apple pendente: compilar/linkar HypouShared no Mac e rodar HypouHostUITests com Xcode, checar VoiceOver, texto ampliado, modo escuro e Reduzir Transparência em aparelho/simulador. Nunca disponibilizar a demonstração como sessão de produção.
