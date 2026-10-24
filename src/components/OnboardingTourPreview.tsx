import { useEffect, useRef, useState } from "react";
import { useReducedMotion } from "framer-motion";
import { RotateCcw } from "lucide-react";

const PREVIEWS = {
  explore: { image: "explore-actions", height: 360, target: "details", alt: "Área ampliada da tela Explorar do HYPOU, com nome, valor e Detalhes do mesmo iPhone mostrado acima." },
  proposal: { image: "proposal", height: 553, target: null, alt: "Tela de proposta do HYPOU: MacBook selecionado como oferta pelo iPhone, valor, opção de dinheiro e Enviar proposta." },
};

function GestureDemo() {
  const reduceMotion = useReducedMotion();
  const videoRef = useRef<HTMLVideoElement>(null);
  const [playing, setPlaying] = useState(true);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    let active = true;
    void video.play().catch(() => { if (active) setPlaying(false); });
    return () => { active = false; video.pause(); };
  }, [reduceMotion, failed]);

  const replay = () => {
    const video = videoRef.current;
    if (!video) return;
    video.currentTime = 0;
    setPlaying(true);
    void video.play().catch(() => setPlaying(false));
  };

  return (
    <figure className="tour-preview tour-preview--gesture">
      {reduceMotion || failed ? (
        <img className="tour-demo-video" src="/onboarding/gestures-poster.webp" width={660} height={1152} alt="Captura real do HYPOU com o produto inteiro, seus detalhes e os botões X e coração." />
      ) : (
        <video ref={videoRef} className="tour-demo-video" src="/onboarding/gestures.mp4" poster="/onboarding/gestures-poster.webp" width={660} height={1152} autoPlay muted playsInline preload="auto" aria-label="Demonstração gravada no HYPOU: passar, curtir e tocar no coração" onPlay={() => setPlaying(true)} onPause={() => setPlaying(false)} onEnded={() => setPlaying(false)} onError={() => setFailed(true)} />
      )}
      {!reduceMotion && !failed && <button type="button" className="tour-demo-replay" disabled={playing} onClick={replay} aria-label="Repetir demonstração" title="Repetir demonstração"><RotateCcw size={18} aria-hidden="true" /></button>}
      <figcaption className="sr-only">Demonstração dos gestos, gravada no simulador com anúncios fictícios: arraste à esquerda para passar, à direita para curtir ou toque no coração para propor uma troca. Assistir não envia nenhuma ação.</figcaption>
    </figure>
  );
}

export default function OnboardingTourPreview({ step }: { step: number }) {
  if (step === 1) return <GestureDemo />;
  const preview = PREVIEWS[step === 0 ? "explore" : "proposal"];

  return (
    <figure className={`tour-preview${preview.target ? "" : " tour-preview--proposal"}`}>
      <img className="tour-product" src="/onboarding/product.webp" width={440} height={750} alt="iPhone do anúncio, inteiro, em uma captura real do HYPOU." decoding="async" />
      <div className="tour-preview-stage">
        <div className="tour-screen">
          <img src={`/onboarding/${preview.image}.webp`} width={660} height={preview.height} alt={preview.alt} decoding="async" />
          {preview.target && <span className={`tour-target tour-target--${preview.target}`} aria-hidden="true" />}
        </div>
      </div>
      <figcaption className="sr-only">Exemplo com telas reais do HYPOU.</figcaption>
    </figure>
  );
}
