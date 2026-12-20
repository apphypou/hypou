import { useEffect, useState } from "react";
import { useNavigate, useSearchParams, Link } from "react-router-dom";
import { supabase } from "@/integrations/supabase/client";
import { isAuthRetryableFetchError } from "@supabase/supabase-js";
import { ArrowLeft, EnvelopeOpen as MailCheck } from "@phosphor-icons/react";
import { HYPOU_LOGO as logoHypou } from "@/config/brand";
import NeonButton from "@/components/NeonButton";
import { useToast } from "@/hooks/use-toast";
import { InputOTP, InputOTPGroup, InputOTPSlot } from "@/components/ui/input-otp";

const getConfirmationErrorMessage = (message?: string) => {
  const normalized = (message || "").toLowerCase();

  if (normalized.includes("expired")) return "Código expirado. Peça um novo.";
  if (normalized.includes("invalid")) return "Código inválido. Confere os dígitos.";
  if (normalized.includes("rate limit") || normalized.includes("too many")) {
    return "Aguarde alguns instantes antes de pedir outro código.";
  }
  if (normalized.includes("email") && normalized.includes("not found")) {
    return "Não encontramos este cadastro. Confira o e-mail informado.";
  }

  return "Não foi possível concluir a confirmação agora. Tente novamente.";
};

const ConfirmarCodigo = () => {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { toast } = useToast();
  const email = params.get("email") || "";

  const [code, setCode] = useState("");
  const [loading, setLoading] = useState(false);
  const [resending, setResending] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [confirmationUncertain, setConfirmationUncertain] = useState(false);
  const busy = loading || resending;

  useEffect(() => {
    if (!email) {
      navigate("/cadastro", { replace: true });
    }
  }, [email, navigate]);

  useEffect(() => {
    if (cooldown <= 0) return;
    const t = setTimeout(() => setCooldown((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [cooldown]);

  const handleVerify = async (token: string) => {
    if (busy) return;
    setLoading(true);
    const { error } = await supabase.auth.verifyOtp({
      email,
      token,
      type: "signup",
    });

    // Se já existe sessão (verificação anterior já passou), segue o fluxo
    if (error) {
      const message = error.message;
      const { data: sess } = await supabase.auth.getSession();
      if (sess.session) {
        setLoading(false);
        navigate("/onboarding", { replace: true });
        return;
      }
      setLoading(false);
      if (isAuthRetryableFetchError(error)) {
        setConfirmationUncertain(true);
        toast({
          title: "Não foi possível confirmar a resposta",
          description: "Tente o código novamente. Se o e-mail já foi confirmado, vá para o login.",
          variant: "destructive",
        });
        return;
      }
      toast({
        title: "Não rolou",
        description: getConfirmationErrorMessage(message),
        variant: "destructive",
      });
      setCode("");
      return;
    }

    setLoading(false);
    toast({ title: "E-mail confirmado!" });
    navigate("/onboarding", { replace: true });
  };

  const handleResend = async () => {
    if (busy || cooldown > 0) return;
    setResending(true);
    const { error } = await supabase.auth.resend({ type: "signup", email });
    setResending(false);
    if (error) {
      toast({
        title: "Erro ao reenviar",
        description: getConfirmationErrorMessage(error.message),
        variant: "destructive",
      });
      return;
    }
    setCooldown(60);
    toast({ title: "Novo código enviado" });
  };

  return (
    <div className="dark relative flex min-h-[100dvh] flex-col items-center justify-center overflow-y-auto bg-background px-6 py-10 font-display text-foreground antialiased">
      <Link
        to="/cadastro"
        className="absolute left-6 top-[calc(env(safe-area-inset-top)+1.5rem)] text-muted-foreground transition-colors hover:text-foreground"
        aria-label="Voltar para cadastro"
      >
        <ArrowLeft className="h-5 w-5" />
      </Link>

      <div className="flex w-full max-w-sm flex-col items-center pb-6">
        
        <div className="w-14 h-14 rounded-full bg-primary/10 border border-primary/20 flex items-center justify-center mb-4">
          <MailCheck className="w-6 h-6 text-primary" />
        </div>
        <h1 className="text-xl font-bold text-foreground text-center">Confirme seu e-mail</h1>
        <p className="text-muted-foreground text-sm mt-2 text-center">
          Enviamos um código de 6 dígitos para
          <br />
          <span className="text-foreground font-medium">{email}</span>
        </p>
      </div>

      <div className="flex w-full max-w-sm flex-col items-center gap-6">
        <InputOTP
          maxLength={6}
          value={code}
          onChange={(val) => {
            setCode(val);
            if (val.length === 6) handleVerify(val);
          }}
          disabled={busy}
        >
          <InputOTPGroup>
            <InputOTPSlot index={0} />
            <InputOTPSlot index={1} />
            <InputOTPSlot index={2} />
            <InputOTPSlot index={3} />
            <InputOTPSlot index={4} />
            <InputOTPSlot index={5} />
          </InputOTPGroup>
        </InputOTP>

        <NeonButton
          onClick={() => handleVerify(code)}
          disabled={busy || code.length !== 6}
          className="w-full"
        >
          {loading ? "Confirmando..." : "Confirmar"}
        </NeonButton>

        <button
          type="button"
          onClick={handleResend}
          disabled={busy || cooldown > 0}
          className="text-sm text-muted-foreground hover:text-primary transition-colors disabled:opacity-50"
        >
          {cooldown > 0
            ? `Reenviar em ${cooldown}s`
            : resending
              ? "Enviando..."
              : "Não recebi o código — reenviar"}
        </button>
        {confirmationUncertain && (
          <Link to="/login" className="text-sm font-medium text-primary hover:underline">
            Ir para o login
          </Link>
        )}
      </div>
    </div>
  );
};

export default ConfirmarCodigo;
