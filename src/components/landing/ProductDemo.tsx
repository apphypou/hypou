import { useEffect, useRef, useState } from "react";
import { ArrowUpRight, Pause, Play } from "lucide-react";

const scenes = [
  { title: "Explore os achados.", action: "Explorar", description: "Veja as fotos e os detalhes. Encontrou algo que combina com você? É por aí que começa.", image: "/marketing/explorar.webp", video: "/marketing/explorar.mp4", alt: "Explorar fotos de um anúncio no aplicativo HYPOU" },
  { title: "Ofereça o que você tem.", action: "Propor", description: "Escolha seu item e monte uma proposta. A outra pessoa pode ver os detalhes e decidir.", image: "/marketing/proposta.webp", video: "/marketing/propor.mp4", alt: "Montar uma proposta com um item no aplicativo HYPOU" },
  { title: "Deu certo? Bora combinar.", action: "Negociar", description: "Depois do aceite, o chat aproxima vocês para combinar o lugar e conferir os itens com calma.", image: "/marketing/conversa.webp", alt: "Conversa após uma proposta aceita no aplicativo HYPOU" },
];

export default function ProductDemo() {
  const [active, setActive] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [visible, setVisible] = useState(false);
  const [reducedMotion, setReducedMotion] = useState(false);
  const [failedVideo, setFailedVideo] = useState<string | null>(null);
  const section = useRef<HTMLElement>(null);
  const video = useRef<HTMLVideoElement>(null);
  const scene = scenes[active];

  useEffect(() => {
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");
    const update = () => { setReducedMotion(media.matches); if (media.matches) setPlaying(false); };
    update();
    media.addEventListener("change", update);
    const observer = new IntersectionObserver(([entry]) => setVisible(entry.isIntersecting), { threshold: 0.25 });
    if (section.current) observer.observe(section.current);
    return () => { media.removeEventListener("change", update); observer.disconnect(); };
  }, []);

  useEffect(() => {
    const player = video.current;
    if (!player) return;
    if (playing && visible) {
      void player.play().catch(() => setPlaying(false));
    } else player.pause();
  }, [active, playing, visible, reducedMotion]);

  return <section ref={section} id="o-app" className="marketing-demo marketing-wrap" aria-labelledby="demo-title">
    <div className="demo-copy">
      <p className="marketing-eyebrow">DO “CURTI” AO “COMBINADO”.</p>
      <h2 id="demo-title">Encontrou. Propôs.<br /><span>Bora combinar.</span></h2>
      <p className="section-description">Um app para encontrar possibilidades no que você já tem.</p>
      <div className="demo-scenes" role="group" aria-label="Etapas da demonstração">
        {scenes.map((item, index) => <button key={item.action} type="button" className={`demo-scene ${active === index ? "is-active" : ""}`} aria-label={`${item.action}: ${item.title}`} aria-pressed={active === index} aria-controls="demo-screen" onClick={() => { setActive(index); setPlaying(false); if (video.current) video.current.currentTime = 0; }}>
          <span className="demo-number">0{index + 1}</span><span><strong className="demo-full-title">{item.title}</strong><strong className="demo-short-title">{item.action}</strong></span><ArrowUpRight size={20} aria-hidden="true" />
        </button>)}
      </div>
      <p className="demo-description">{scene.description}</p>
      <div className="demo-controls">
        {scene.video && failedVideo !== scene.video && <button type="button" className="demo-playback" aria-label={playing ? "Pausar demonstração" : "Reproduzir demonstração"} onClick={() => setPlaying(!playing)}>{playing ? <Pause size={16} aria-hidden="true" /> : <Play size={16} aria-hidden="true" />}{playing ? "Pausar demonstração" : "Reproduzir demonstração"}</button>}
        {scene.video && failedVideo === scene.video && <p className="demo-media-error" role="status">O vídeo não carregou. Você pode continuar pelas telas do app.</p>}
      </div>
    </div>
    <div className="demo-stage">
      <div className="demo-orbit" aria-hidden="true" />
      <div id="demo-screen" className="marketing-phone demo-phone" role="region" aria-label={`Demonstração: ${scene.action}`}>
        {scene.video && failedVideo !== scene.video && (!reducedMotion || playing)
          ? <video key={scene.video} ref={video} src={scene.video} poster={scene.image} muted loop playsInline preload="none" aria-label={scene.alt} onError={() => { setFailedVideo(scene.video ?? null); setPlaying(false); }} />
          : <img key={scene.image} src={scene.image} alt={scene.alt} width="660" height="1434" loading="lazy" />}
      </div>
      <p className="demo-caption"><span aria-hidden="true" /> Telas reais do app · itens ilustrativos</p>
    </div>
  </section>;
}
