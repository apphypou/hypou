import { ArrowLeft } from "lucide-react";
import { Link, useNavigate } from "react-router-dom";
import DocumentLayout from "@/components/landing/DocumentLayout";

const Privacidade = () => {
  const navigate = useNavigate();

  return (
    <DocumentLayout>
      <header className="relative z-40 flex items-center gap-3 px-6 pt-6 pb-4">
        <button
          aria-label="Voltar"
          onClick={() => navigate(-1)}
          className="h-10 w-10 rounded-full flex items-center justify-center bg-card border border-foreground/10 text-foreground/60 hover:text-foreground transition-all shrink-0"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <h1 className="text-foreground text-lg font-bold">Política de Privacidade</h1>
      </header>

      <main className="flex-1 w-full px-6 overflow-y-auto no-scrollbar pb-12">
        <div className="max-w-none space-y-1">
          <p className="text-muted-foreground text-xs mb-4">Última atualização: 5 de outubro de 2026</p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">1. Dados Coletados</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Coletamos: dados de cadastro (nome, e-mail e senha protegida de forma não reversível); dados de perfil (foto, bio, localização aproximada); dados de uso (itens cadastrados, trocas, avaliações); dados técnicos (IP, dispositivo, navegador).
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">2. Finalidade do Tratamento</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Seus dados são utilizados para: operar e melhorar a plataforma; facilitar trocas entre usuários; personalizar sua experiência; enviar notificações relevantes; garantir a segurança da plataforma; cumprir obrigações legais.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">3. Base Legal (LGPD)</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Tratamos seus dados com base em: consentimento (Art. 7º, I); execução de contrato (Art. 7º, V); legítimo interesse (Art. 7º, IX); cumprimento de obrigação legal (Art. 7º, II). Conforme a Lei Geral de Proteção de Dados (Lei 13.709/2018).
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">4. Compartilhamento de Dados</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Compartilhamos dados limitados com: outros usuários (nome, foto, localização — visíveis no perfil público); prestadores de serviços (infraestrutura, armazenamento); autoridades (quando exigido por lei). Não vendemos seus dados para terceiros.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">5. Armazenamento e Segurança</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Adotamos controle de acesso e criptografia em trânsito e em repouso para proteger os dados.
            Senhas são armazenadas de forma não reversível. As mídias dos anúncios aguardam aprovação
            em armazenamento privado; após a aprovação, ficam acessíveis aos usuários que consultam o anúncio.
            Conversas e seus anexos têm acesso restrito aos participantes e à equipe autorizada de suporte.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">Análise de anúncios com IA</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Com sua autorização antes do envio, compartilhamos título, descrição, categoria, condição, preço,
            fotos e miniatura do vídeo do anúncio com serviços de IA de terceiros para moderação e avaliação
            de preço. O vídeo em si não é enviado para análise por IA. Pesquisas de preço podem compartilhar
            o nome do produto com serviços de pesquisa de mercado. Não enviamos sua localização nesse fluxo.
            Esses prestadores podem processar dados fora do Brasil, com medidas de proteção aplicáveis.
            Evite incluir dados pessoais em textos e mídias.
            Registramos a versão e a data da autorização. Sem ela, a análise automática e a publicação não
            são realizadas. Para revogar a autorização ou solicitar a exclusão de dados enviados, entre em
            contato pelo e-mail indicado nesta política. A revogação não desfaz análises já realizadas.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">Localização aproximada</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Usamos a cidade ou região informada e coordenadas aproximadas para recomendar produtos próximos.
            As coordenadas são arredondadas antes do armazenamento. As distâncias exibidas são estimativas;
            o cadastro de localização não solicita seu endereço residencial completo.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">6. Seus Direitos</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Conforme a LGPD, você tem direito a: confirmar o tratamento de seus dados; acessar seus dados; corrigir dados incompletos ou desatualizados; solicitar anonimização ou exclusão; revogar consentimento; solicitar portabilidade. Para exercer seus direitos, entre em contato pelo e-mail: hypouapp@gmail.com
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">7. Retenção de Dados</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Mantemos seus dados enquanto sua conta estiver ativa. A exclusão pode ser solicitada no app,
            em Perfil → Configurações → Excluir conta, ou pelo e-mail de contato indicado abaixo. Após confirmar
            a titularidade, removemos os dados associados em até 30 dias. Se houver retenção necessária
            por obrigação legal, informaremos quais dados, o motivo e o prazo aplicável.
          </p>
          <Link to="/excluir-conta" className="inline-flex min-h-11 items-center font-semibold text-primary underline">
            Solicitar exclusão da conta ou dos dados
          </Link>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">8. Cookies</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Utilizamos cookies e armazenamento local para manter sua sessão ativa e preferências (como tema claro/escuro). Não utilizamos cookies de rastreamento de terceiros.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">9. Menores de Idade</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            O Hypou é destinado a maiores de 18 anos. Não coletamos intencionalmente dados de menores. Se identificarmos uma conta de menor, ela será encerrada.
          </p>

          <h2 className="text-foreground text-base font-bold mt-6 mb-2">10. Contato do Encarregado (DPO)</h2>
          <p className="text-foreground/80 text-sm leading-relaxed">
            Para questões relacionadas à proteção de dados, entre em contato com nosso Encarregado de Proteção de Dados pelo e-mail: hypouapp@gmail.com
          </p>
        </div>
      </main>
    </DocumentLayout>
  );
};

export default Privacidade;
