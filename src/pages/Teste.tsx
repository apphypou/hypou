import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, CheckCircle2, MessageCircle } from "lucide-react";
import StoreBadge from "@/components/landing/StoreBadge";
import { APP_STORE_URL } from "@/config/storeLinks";
import { supabase } from "@/integrations/supabase/client";

export default function Teste() {
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [platform, setPlatform] = useState<"ios" | "android">("android");
  const [privacyAccepted, setPrivacyAccepted] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState("");
  const [attempted, setAttempted] = useState(false);
  const errorSummary = useRef<HTMLParagraphElement>(null);
  const nameError = attempted && !name.trim();
  const emailError = attempted && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());
  const consentError = attempted && !privacyAccepted;

  useEffect(() => { if (error) errorSummary.current?.focus(); }, [error]);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isSubmitting) return;
    setAttempted(true);
    setError("");
    if (!name.trim() || !email.trim() || !privacyAccepted) {
      setError("Informe seu nome e e-mail e aceite o aviso de privacidade.");
      return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setError("Confira seu e-mail e tente novamente.");
      return;
    }
    setIsSubmitting(true);
    try {
      const { error: registrationError } = await supabase.rpc("register_beta_tester", {
        p_name: name.trim(), p_email: email.trim(), p_platform: "android", p_privacy_accepted: privacyAccepted,
      });
      if (registrationError) throw registrationError;
      setSubmitted(true);
    } catch {
      setError("Não foi possível concluir seu cadastro agora. Seus dados continuam aqui. Tente novamente em instantes.");
    } finally {
      setIsSubmitting(false);
    }
  };

  return <main id="conteudo" tabIndex={-1} className="signup-page marketing-wrap">
    <section className="signup-copy" aria-labelledby="signup-title">
      <p className="marketing-eyebrow">GOOGLE PLAY EM BREVE.</p>
      <h1 id="signup-title">Android,<br /><span>já já a gente<br />dá um HYPOU.</span></h1>
      <p>O aplicativo está aguardando publicação na Google Play. Deixe seu contato para receber novidades sobre a disponibilidade e o acesso no Android.</p>
      <p>Usa iPhone? O HYPOU já está na App Store.</p>
      <StoreBadge store="apple" href={APP_STORE_URL} />
    </section>
    <section className="signup-form" aria-label="Receber novidades do HYPOU no Android">
      {submitted ? <div className="signup-success" role="status">
        <CheckCircle2 size={42} aria-hidden="true" /><p className="marketing-eyebrow">VOCÊ ESTÁ NA LISTA.</p><h2>Cadastro recebido.</h2>
        <p>Avisaremos por e-mail sobre a disponibilidade e o acesso ao HYPOU no Android.</p>
        <a className="marketing-text-link" href="https://chat.whatsapp.com/KWTaRcCEzHcHw5xs0b9ilO" target="_blank" rel="noopener noreferrer"><MessageCircle size={18} aria-hidden="true" /> Entrar no grupo do WhatsApp</a>
      </div> : <>
        <h2>Fique por dentro.</h2><p>Cadastre seu interesse. A gente avisa por e-mail.</p>
        <fieldset className="signup-platforms"><legend>Seu celular</legend>{[{ value: "android", label: "Android" }, { value: "ios", label: "iPhone" }].map(({ value, label }) => <label key={value}><input type="radio" name="platform" value={value} checked={platform === value} onChange={() => { setPlatform(value as "ios" | "android"); setError(""); }} />{label}</label>)}</fieldset>
        {platform === "ios" ? <div><p className="signup-guidance">No iPhone, você já pode baixar. Não precisa entrar na lista.</p><StoreBadge store="apple" href={APP_STORE_URL} /></div> : <form onSubmit={handleSubmit} noValidate aria-busy={isSubmitting}>
          <label className="signup-field">Nome<input required autoComplete="name" aria-invalid={nameError} aria-describedby={nameError ? "signup-name-error" : undefined} value={name} onChange={(event) => { setName(event.target.value); setError(""); }} />{nameError && <span id="signup-name-error" className="signup-field-error">Informe seu nome.</span>}</label>
          <label className="signup-field">E-mail<input required type="email" autoComplete="email" aria-invalid={emailError} aria-describedby={`beta-email-guidance${emailError ? " signup-email-error" : ""}`} value={email} onChange={(event) => { setEmail(event.target.value); setError(""); }} />{emailError && <span id="signup-email-error" className="signup-field-error">Informe um e-mail válido.</span>}</label>
          <p id="beta-email-guidance" className="signup-guidance">Para receber acesso de teste, informe o e-mail da Conta Google que você usa na Play Store.</p>
          <label className="signup-consent"><input required type="checkbox" checked={privacyAccepted} aria-invalid={consentError} aria-describedby={consentError ? "signup-consent-error" : undefined} onChange={(event) => { setPrivacyAccepted(event.target.checked); setError(""); }} /><span>Concordo que o HYPOU use meu nome e e-mail para enviar novidades e informações de acesso, conforme a <Link to="/privacidade">Política de Privacidade</Link>.</span></label>
          {consentError && <p id="signup-consent-error" className="signup-field-error">Aceite o aviso de privacidade para entrar na lista.</p>}
          {error && <p ref={errorSummary} tabIndex={-1} className="signup-error signup-error-summary" role="alert">{error}</p>}
          <button className="marketing-button" type="submit" disabled={isSubmitting}>{isSubmitting ? "Enviando…" : "Quero participar da lista"}<ArrowRight size={18} aria-hidden="true" /></button>
        </form>}
      </>}
    </section>
  </main>;
}
