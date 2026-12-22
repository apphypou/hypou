import { MIN_PASSWORD_LENGTH, passwordUpdateErrorMessage, passwordValidationError } from "@/lib/passwordPolicy";
import { useState, useEffect } from "react";
import { useLocation, useNavigate, useSearchParams, Link } from "react-router-dom";
import { Lock, Check, Eye, EyeSlash as EyeOff, ArrowLeft, EnvelopeOpen as MailCheck } from "@phosphor-icons/react";
import { HYPOU_LOGO as logoHypou } from "@/config/brand";
import { supabase } from "@/integrations/supabase/client";
import NeonButton from "@/components/NeonButton";
import { useToast } from "@/hooks/use-toast";
import { InputOTP, InputOTPGroup, InputOTPSlot } from "@/components/ui/input-otp";
import { getErrorMessage } from "@/lib/utils";
import { getAuthRedirectUrl, markOAuthPending } from "@/lib/authRedirect";
import { Capacitor } from "@capacitor/core";

const ResetPassword = ({ admin = false }: { admin?: boolean }) => {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { toast } = useToast();
  const recoveryVerified = useLocation().state?.passwordRecoveryVerified === true;

  // Step state
  const [step, setStep] = useState<"code" | "password">(recoveryVerified ? "password" : "code");
  const [verifiedSession, setVerifiedSession] = useState(recoveryVerified);

  // Code step
  const emailParam = params.get("email") || "";
  const [email, setEmail] = useState(emailParam);
  const [code, setCode] = useState("");
  const [verifying, setVerifying] = useState(false);
  const [resending, setResending] = useState(false);
  const [resendCooldown, setResendCooldown] = useState(0);

  // Password step
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);
  const [loading, setLoading] = useState(false);

  // If user arrived via magic link (hash contains recovery tokens), Supabase
  // automatically creates a recovery session. Skip the code step.
  useEffect(() => {
    const hash = window.location.hash;
    if (recoveryVerified || hash.includes("type=recovery")) {
      setStep("password");
      setVerifiedSession(true);
    }
    const { data: { subscription } } = supabase.auth.onAuthStateChange((event) => {
      if (event === "PASSWORD_RECOVERY") {
        setStep("password");
        setVerifiedSession(true);
      }
    });
    return () => subscription.unsubscribe();
  }, [recoveryVerified]);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = setTimeout(() => setResendCooldown(seconds => seconds - 1), 1000);
    return () => clearTimeout(timer);
  }, [resendCooldown]);

  const handleResend = async () => {
    if (resending || verifying || resendCooldown > 0) return;
    if (!email.trim()) {
      toast({ title: "Informe seu e-mail", variant: "destructive" });
      return;
    }
    setResending(true);
    try {
      if (Capacitor.isNativePlatform()) markOAuthPending();
      const { error } = await supabase.auth.resetPasswordForEmail(email.trim(), {
        redirectTo: getAuthRedirectUrl(admin ? "/admin/reset-password" : "/reset-password"),
      });
      if (error) throw error;
      setCode("");
      setResendCooldown(60);
      toast({
        title: "Confira seu e-mail",
        description: "Se houver uma conta com esse endereço, você receberá novas instruções.",
      });
    } catch (error) {
      toast({
        title: "Erro ao reenviar",
        description: getErrorMessage(error, "Não foi possível reenviar o código. Tente novamente."),
        variant: "destructive",
      });
    } finally {
      setResending(false);
    }
  };

  const handleVerify = async (token: string) => {
    if (verifying || resending) return;
    if (!email) {
      toast({ title: "Informe seu e-mail", variant: "destructive" });
      return;
    }
    setVerifying(true);
    const { error } = await supabase.auth.verifyOtp({
      email,
      token,
      type: "recovery",
    });
    setVerifying(false);
    if (error) {
      const msg = (error.message || "").toLowerCase();
      const friendly =
        msg.includes("expired") ? "Código expirado. Solicite um novo."
        : msg.includes("invalid") ? "Código inválido. Confere os dígitos."
        : getErrorMessage(error, "Não foi possível verificar o código. Tente novamente.");
      toast({ title: "Não rolou", description: friendly, variant: "destructive" });
      setCode("");
      return;
    }
    setVerifiedSession(true);
    setStep("password");
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    // M10: bloqueia troca de senha sem fluxo de recovery verificado
    if (!verifiedSession) {
      toast({ title: "Sessão de recuperação inválida", description: "Solicite um novo e-mail de recuperação.", variant: "destructive" });
      return;
    }
    if (password !== confirm) {
      toast({ title: "As senhas não coincidem", variant: "destructive" });
      return;
    }
    const passwordError = passwordValidationError(password);
    if (passwordError) {
      toast({ title: passwordError, variant: "destructive" });
      return;
    }
    setLoading(true);
    try {
      const { error } = await supabase.auth.updateUser({ password });
      if (error) throw error;
      toast({ title: "Senha atualizada com sucesso!" });
      navigate(admin ? "/admin/login" : "/explorar");
    } catch (error) {
      const msg = error instanceof Error ? error.message.toLowerCase() : "";
      const friendly = passwordUpdateErrorMessage(error) ?? (
        msg.includes("different from the old password") || msg.includes("same as the old password") || msg.includes("same password")
          ? "A nova senha precisa ser diferente da atual."
        : msg.includes("at least") || msg.includes("weak") || msg.includes("short")
          ? "Use no mínimo 12 caracteres, com letras e números."
        : msg.includes("rate limit")
          ? "Muitas tentativas, aguarde um momento."
        : "Não foi possível atualizar a senha. Tente novamente."
      );
      toast({ title: "Erro", description: friendly, variant: "destructive" });
    } finally {
      setLoading(false);
    }
  };

  if (admin && !verifiedSession) {
    return (
      <main className="dark flex min-h-[100dvh] flex-col items-center justify-center gap-4 bg-background p-6 text-center text-foreground">
        <h1 className="text-2xl font-bold">Redefinir senha</h1>
        <p className="text-muted-foreground" role="status">Abra o link recebido por e-mail neste mesmo navegador.</p>
        <Link to="/admin/recuperar-senha" className="font-semibold text-primary hover:underline">Solicitar um novo link</Link>
      </main>
    );
  }

  if (step === "code" && !verifiedSession) {
    return (
      <div className="dark relative flex min-h-[100dvh] flex-col items-center overflow-y-auto bg-background px-6 py-10 font-display text-foreground antialiased">
        <div className="w-full max-w-sm flex items-center justify-start mb-4">
          <Link to={admin ? "/admin/recuperar-senha" : "/recuperar-senha"} className="text-muted-foreground hover:text-foreground transition-colors">
            <ArrowLeft className="w-5 h-5" />
          </Link>
        </div>

        <div className="flex flex-col items-center pb-6 w-full max-w-sm">
          <div className="w-14 h-14 rounded-full bg-primary/10 border border-primary/20 flex items-center justify-center mb-4">
            <MailCheck className="w-6 h-6 text-primary" />
          </div>
          <h1 className="text-xl font-bold text-foreground text-center">Código de recuperação</h1>
          <p className="text-muted-foreground text-sm mt-2 text-center">
            Digite o código de 6 dígitos que enviamos pro seu e-mail.
          </p>
        </div>

        <div className="w-full max-w-sm flex flex-col items-center gap-6">
          {!emailParam && (
            <input
              type="email"
              placeholder="Seu e-mail"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              disabled={resending}
              className="w-full h-14 px-5 rounded-xl bg-secondary border border-border text-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-primary/50"
            />
          )}

          <InputOTP
            maxLength={6}
            value={code}
            onChange={(val) => {
              setCode(val);
              if (val.length === 6) handleVerify(val);
            }}
            disabled={verifying || resending}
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
            disabled={verifying || resending || code.length !== 6}
            className="w-full"
          >
            {verifying ? "Verificando..." : "Confirmar"}
          </NeonButton>

          <button
            type="button"
            onClick={handleResend}
            disabled={resending || verifying || resendCooldown > 0}
            className="min-h-11 px-2 text-sm text-muted-foreground hover:text-primary transition-colors disabled:opacity-60"
          >
            {resending ? "Reenviando..." : resendCooldown > 0 ? `Reenviar em ${resendCooldown}s` : "Não recebi o código — reenviar"}
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="dark relative flex min-h-[100dvh] flex-col items-center justify-center overflow-y-auto bg-background px-6 py-10 font-display text-foreground antialiased">
      <div className="flex flex-col items-center pb-8 w-full max-w-sm">
        {!admin && <img src={logoHypou} alt="Hypou" className="h-20 w-auto object-contain mb-6" />}
        <h1 className="text-3xl font-bold tracking-tight">
          Nova <span className="gradient-text">Senha</span>
        </h1>
        <p className="text-muted-foreground text-sm mt-2">Digite sua nova senha abaixo</p>
      </div>

      <form onSubmit={handleSubmit} className="flex flex-col gap-4 w-full max-w-sm mt-4">
        <div className="relative">
          <Lock className="absolute left-4 top-1/2 -translate-y-1/2 h-5 w-5 text-muted-foreground" />
          <input
            type={showPassword ? "text" : "password"}
            placeholder="Nova senha (mín. 12 caracteres)"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            disabled={loading}
            required
            minLength={MIN_PASSWORD_LENGTH}
            className="w-full h-14 pl-12 pr-12 rounded-xl bg-secondary border border-border text-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-primary/50 transition-all"
          />
          <button
            type="button"
            onClick={() => setShowPassword(!showPassword)}
            className="absolute right-4 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground transition-colors"
          >
            {showPassword ? <EyeOff className="h-5 w-5" /> : <Eye className="h-5 w-5" />}
          </button>
        </div>
        <div className="relative">
          <Lock className="absolute left-4 top-1/2 -translate-y-1/2 h-5 w-5 text-muted-foreground" />
          <input
            type={showConfirm ? "text" : "password"}
            placeholder="Confirmar nova senha"
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
            disabled={loading}
            required
            minLength={MIN_PASSWORD_LENGTH}
            className="w-full h-14 pl-12 pr-12 rounded-xl bg-secondary border border-border text-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-primary/50 transition-all"
          />
          <button
            type="button"
            onClick={() => setShowConfirm(!showConfirm)}
            className="absolute right-4 top-1/2 -translate-y-1/2 text-muted-foreground hover:text-foreground transition-colors"
          >
            {showConfirm ? <EyeOff className="h-5 w-5" /> : <Eye className="h-5 w-5" />}
          </button>
        </div>
        <NeonButton variant="primary" icon={Check} type="submit" disabled={loading}>
          {loading ? "Salvando..." : "Salvar nova senha"}
        </NeonButton>
      </form>
    </div>
  );
};

export default ResetPassword;
