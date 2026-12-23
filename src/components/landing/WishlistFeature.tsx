import { useEffect, useRef, useState } from "react";
import { ArrowUpRight } from "lucide-react";
import { useMarketingMotion } from "./marketingMotion";
import { transparentVideoSource } from "./transparentVideoSource";

export default function WishlistFeature() {
  const preview = useRef<HTMLElement>(null);
  const video = useRef<HTMLVideoElement>(null);
  const [source] = useState(() => transparentVideoSource("desejos-demo-alpha"));
  const [visible, setVisible] = useState(false);
  const [userPlaying, setUserPlaying] = useState<boolean | null>(null);
  const [playing, setPlaying] = useState(false);
  const [failed, setFailed] = useState(false);
  const { reducedMotion } = useMarketingMotion();
  const shouldPlay = visible && (userPlaying ?? !reducedMotion);

  useEffect(() => {
    let inViewport = false;
    const update = () => setVisible(inViewport && !document.hidden);
    const observer = new IntersectionObserver(([entry]) => {
      inViewport = entry.isIntersecting && entry.intersectionRatio >= (inViewport ? .15 : .35);
      update();
    }, { threshold: [0, .15, .35] });
    if (preview.current) observer.observe(preview.current);
    document.addEventListener("visibilitychange", update);
    return () => { observer.disconnect(); document.removeEventListener("visibilitychange", update); };
  }, []);

  useEffect(() => {
    const player = video.current;
    if (!player) return;
    if (!shouldPlay) { player.pause(); return; }
    let cancelled = false;
    player.muted = true;
    void player.play().catch(() => { if (!cancelled) setPlaying(false); });
    return () => { cancelled = true; player.pause(); };
  }, [shouldPlay, userPlaying, failed]);

  const togglePlayback = () => {
    setUserPlaying(!playing);
    if (playing) video.current?.pause();
    else void video.current?.play().catch(() => setPlaying(false));
  };
  return <section className="marketing-wishlist marketing-wrap" aria-labelledby="wishlist-title">
    <div className="wishlist-copy">
      <h2 id="wishlist-title">Ainda não encontrou?<br /><span>O HYPOU te avisa.</span></h2>
      <p>Cadastre o que você deseja. Quando alguém anunciar esse item, receba uma notificação e faça sua proposta.</p>
      <p className="wishlist-hint">No seu perfil, abra <strong>Meus desejos</strong>, adicione o que você procura e ative o aviso.</p>
      <a className="marketing-button" href="#baixar">Quero encontrar meu próximo item <ArrowUpRight size={18} aria-hidden="true" /></a>
    </div>
    <figure ref={preview} className="wishlist-preview">
      {!failed ? <video ref={video} className="wishlist-video" src={source} poster="/marketing/desejos-demo-poster.webp" autoPlay={shouldPlay} loop playsInline muted preload="none" width="960" height="960" aria-label="Vídeo demonstrativo: cadastrar um desejo e receber uma notificação" aria-describedby="wishlist-demo-caption wishlist-demo-instructions" role="button" tabIndex={0} aria-pressed={playing} onClick={togglePlayback} onKeyDown={(event) => { if (event.key === "Enter" || event.key === " ") { event.preventDefault(); togglePlayback(); } }} onPlay={() => setPlaying(true)} onPause={() => setPlaying(false)} onError={() => { setFailed(true); setPlaying(false); }} />
        : <img className="wishlist-video" src="/marketing/desejos-demo-poster.webp" alt="Demonstração de Meus desejos no HYPOU" width="960" height="960" loading="lazy" />}
      {failed && <a className="demo-playback" href="/marketing/desejos-demo.mp4">Assistir à demonstração</a>}
      <figcaption id="wishlist-demo-caption">Simulação do cadastro. Exemplo de notificação.</figcaption>
      <p className="sr-only" id="wishlist-demo-instructions">Toque no vídeo ou pressione Enter ou espaço para pausar ou retomar. Na demonstração, a pessoa toca em Adicionar desejo, preenche Câmera mirrorless, salva o cadastro e vê o aviso ativo. Depois, uma notificação simulada informa que um item foi anunciado e que ela pode fazer uma proposta.</p>
    </figure>
  </section>;
}
