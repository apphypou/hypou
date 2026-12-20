import { Link, useSearchParams } from "react-router-dom";
import { Capacitor } from "@capacitor/core";
import DocumentLayout from "@/components/landing/DocumentLayout";

export default function ExcluirConta() {
  const [params] = useSearchParams();
  const received = params.get("solicitada") === "1";
  return <DocumentLayout>
    <main className="mx-auto w-full max-w-2xl flex-1 overflow-y-auto px-6 pb-12 pt-8 text-foreground">
      <Link to="/privacidade" className="inline-flex min-h-11 items-center text-primary">Política de Privacidade</Link>
      <h1 className="mt-4 text-2xl font-bold">{received ? "Exclusão solicitada" : "Excluir conta e dados do Hypou"}</h1>
      {received && <p role="status" className="mt-4">Sua solicitação foi recebida e a sessão neste aparelho foi encerrada. A remoção dos dados será processada em até 30 dias.</p>}
      {received && Capacitor.isNativePlatform() && (
        <Link to="/login" replace className="app-button-primary mt-4">Voltar para o login</Link>
      )}
      <h2 className="mt-7 text-lg font-bold">Pelo aplicativo</h2>
      <p className="mt-2">Entre em Perfil → Configurações → Excluir conta e confirme. Você pode solicitar pelo Android ou iPhone, inclusive se a conta estiver vinculada à Apple.</p>
      <h2 className="mt-7 text-lg font-bold">Sem o aplicativo</h2>
      <p className="mt-2">Envie uma solicitação para hypouapp@gmail.com usando o e-mail cadastrado no Hypou. Informe se deseja excluir a conta completa ou apenas dados específicos. Se usou um e-mail privado da Apple ou perdeu acesso ao e-mail, informe isso para orientarmos a confirmação da titularidade. Nunca envie sua senha, código de acesso ou documento por iniciativa própria.</p>
      <a className="my-4 inline-flex min-h-12 items-center rounded-xl bg-primary px-5 font-semibold text-primary-foreground" href="mailto:hypouapp@gmail.com?subject=Solicita%C3%A7%C3%A3o%20de%20exclus%C3%A3o%20-%20Hypou">Solicitar por e-mail</a>
      <h2 className="mt-5 text-lg font-bold">O que será removido</h2>
      <p className="mt-2">A exclusão da conta remove o cadastro, perfil, anúncios, fotos, vídeos, desejos, favoritos e os registros associados de conversas, trocas e avaliações. A remoção é processada em até 30 dias após confirmar a titularidade. Uma solicitação de exclusão parcial deve identificar quais dados você deseja remover.</p>
      <p className="mt-3">Se algum dado precisar ser retido por obrigação legal, informaremos os dados, a finalidade e o prazo aplicável. A exclusão da conta é permanente.</p>
      <h2 id="apple" className="mt-7 text-lg font-bold">Se você usou Entrar com a Apple</h2>
      <p className="mt-2">A exclusão dos dados do Hypou não depende de ter um iPhone. Quando houver uma autorização disponível, tentamos revogar a conexão com a Apple automaticamente. Se isso não for possível, remova também o Hypou em Conta Apple → Início de sessão e segurança → Iniciar sessão com a Apple. Esse passo remove a conexão com a Apple; sua solicitação de exclusão no Hypou continua válida.</p>
      <a className="mt-3 inline-flex min-h-11 items-center text-primary underline" href="https://account.apple.com" target="_blank" rel="noopener noreferrer">Gerenciar minha Conta Apple</a>
    </main>
  </DocumentLayout>;
}
