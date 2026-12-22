import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Envelope as Mail, ArrowLeft, PaperPlaneTilt as Send } from "@phosphor-icons/react";
import { HYPOU_LOGO as logoHypou } from "@/config/brand";
import { supabase } from "@/integrations/supabase/client";
import NeonButton from "@/components/NeonButton";
import { useToast } from "@/hooks/use-toast";
import { getAuthRedirectUrl, markOAuthPending } from "@/lib/authRedirect";
import { Capacitor } from "@capacitor/core";
import { getErrorMessage } from "@/lib/utils";

const RecuperarSenha = ({ admin = false }: { admin?: boolean }) => {
  const resetPath = admin ? "/admin/reset-password" : "/reset-password";
  const [email, setEmail] = useState("");
  const [loading, setLoading] = useState(false);
  const [sent, setSent] = useState(false);
  const { toast } = useToast();
  const navigate = useNavigate();

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    if (Capacitor.isNativePlatform()) markOAuthPending();
    const { error } = await supabase.auth.resetPasswordForEmail(email, {
      redirectTo: getAuthRedirectUrl(resetPath),
    });
    setLoading(false);

    if (error) {
      toast({ title: "Erro", description: getErrorMessage(error, "Não foi possível enviar o código."), variant: "destructive" });
    } else {
      setSent(true);
      toast({ title: "Confira seu e-mail", description: "Se houver uma conta com esse endereço, você receberá as instruções." });
      setTimeout(() => navigate(`${resetPath}?email=${encodeURIComponent(email)}`), 600);
    }
  };

  return (
    <div className="dark relative flex min-h-[100dvh] flex-col items-center justify-center overflow-y-auto bg-background px-6 py-10 font-display text-foreground antialiased">
      <div className="flex flex-col items-center pb-8 w-full max-w-sm">
        {!admin && <img src={logoHypou} alt="Hypou" className="h-20 w-auto object-contain mb-6" />}
        <h1 className="text-3xl font-bold tracking-tight">
          Recuperar <span className="gradient-text">Senha</span>
        </h1>
        <p className="text-muted-foreground text-sm mt-2 text-center">
          {sent
            ? "Se houver uma conta com esse endereço, enviaremos as instruções. Confira também o spam."
            : "Digite seu e-mail para receber as instruções e redefinir sua senha."}
        </p>
      </div>

      {!sent ? (
        <form onSubmit={handleSubmit} className="flex flex-col gap-4 w-full max-w-sm mt-4">
          <div className="relative">
            <Mail className="absolute left-4 top-1/2 -translate-y-1/2 h-5 w-5 text-muted-foreground" />
            <input
              type="email"
              placeholder="Seu e-mail"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
              className="w-full h-14 pl-12 pr-5 rounded-xl bg-secondary border border-border text-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-primary/50 transition-all"
            />
          </div>
          <NeonButton variant="primary" icon={Send} type="submit" disabled={loading}>
            {loading ? "Enviando..." : "Enviar link"}
          </NeonButton>
        </form>
      ) : (
        <div className="mt-4 w-full max-w-sm">
          <NeonButton variant="outline" icon={ArrowLeft} iconPosition="left" onClick={() => setSent(false)}>
            Tentar outro e-mail
          </NeonButton>
        </div>
      )}

      <div className="pt-8 text-center">
        {admin && <Link to="/admin/reset-password" className="mb-4 block text-primary text-sm font-semibold hover:underline">
          Já tenho um código
        </Link>}
        <Link to={admin ? "/admin/login" : "/login"} className="text-primary text-sm font-semibold hover:underline flex items-center gap-1 justify-center">
          <ArrowLeft className="h-4 w-4" /> Voltar ao login
        </Link>
      </div>
    </div>
  );
};

export default RecuperarSenha;
