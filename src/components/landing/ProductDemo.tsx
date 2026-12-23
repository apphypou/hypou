import { useCallback, useEffect, useRef, useState } from "react";
import { motion } from "framer-motion";
import { ArrowUpRight, Pause, Play, RotateCcw, Volume2, VolumeX } from "lucide-react";
import { marketingEase, useMarketingMotion } from "./marketingMotion";
import { transparentVideoSource } from "./transparentVideoSource";

const scenes = [
  { title: "Explore os achados.", action: "Explorar", description: "Explore as fotos e os detalhes do anúncio.", image: "/marketing/hypou-film-inicio.webp", at: 0, alt: "Explorar fotos de um anúncio no aplicativo HYPOU", word: "Encontrou." },
  { title: "Ofereça o que você tem.", action: "Propor", description: "Escolha seu item e envie uma proposta.", image: "/marketing/hypou-film-propor.webp", at: 9, alt: "Montar uma proposta com um item no aplicativo HYPOU", word: "Propôs." },
  { title: "Deu certo? Bora combinar.", action: "Negociar", description: "Proposta aceita? Combine os detalhes pelo chat.", image: "/marketing/hypou-film-conversar.webp", at: 18, alt: "Conversa após uma proposta aceita no aplicativo HYPOU", word: "Combinou." },
];

export default function ProductDemo() {
  const [active, setActive] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [muted, setMuted] = useState(true);
  const [soundBlocked, setSoundBlocked] = useState(false);
  const [visible, setVisible] = useState(false);
  const [failedVideo, setFailedVideo] = useState(false);
  const [animateScene, setAnimateScene] = useState(false);
  const [source] = useState(() => transparentVideoSource("hypou-film-alpha"));
  const { reducedMotion } = useMarketingMotion();
  const filmViewport = useRef<HTMLDivElement>(null);
  const video = useRef<HTMLVideoElement | null>(null);
  const pendingSeek = useRef<number | null>(null);
  const hasStarted = useRef(false);
  const captureVideo = useCallback((player: HTMLVideoElement | null) => {
    if (!player && video.current && pendingSeek.current === null) pendingSeek.current = video.current.currentTime;
    video.current = player;
  }, []);
  const lastChange = useRef(-Infinity);
  const scene = scenes[active];

  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => {
      // Hysteresis avoids restarting when the film hovers around one boundary.
      setVisible(current => entry.isIntersecting && entry.intersectionRatio >= (current ? .15 : .35));
    }, { threshold: [0, .15, .35] });
    if (filmViewport.current) observer.observe(filmViewport.current);
    return () => observer.disconnect();
  }, []);

  useEffect(() => { if (reducedMotion) setPlaying(false); }, [reducedMotion]);

  useEffect(() => {
    if (!visible || document.hidden) { setPlaying(false); return; }
    if (reducedMotion || failedVideo) return;
    pendingSeek.current = 0;
    if (video.current) {
      video.current.currentTime = 0;
      if (video.current.readyState > 0) pendingSeek.current = null;
    }
    hasStarted.current = true;
    setActive(0);
    setAnimateScene(false);
    setMuted(false);
    setSoundBlocked(false);
    setPlaying(true);
  }, [visible, reducedMotion, failedVideo]);

  useEffect(() => {
    const player = video.current;
    if (!player) return;
    if (!playing || !visible || document.hidden) { player.pause(); return; }
    let cancelled = false;
    void player.play().catch(async (error: unknown) => {
      if (cancelled) return;
      if (error instanceof DOMException && error.name === "NotAllowedError" && !player.muted) {
        player.muted = true;
        setMuted(true);
        setSoundBlocked(true);
        try { await player.play(); }
        catch { if (!cancelled) setPlaying(false); }
      } else {
        setPlaying(false);
      }
    });
    return () => { cancelled = true; player.pause(); };
  }, [playing, visible, reducedMotion, failedVideo]);

  useEffect(() => {
    const pauseWhenHidden = () => { if (document.hidden) setPlaying(false); };
    document.addEventListener("visibilitychange", pauseWhenHidden);
    return () => document.removeEventListener("visibilitychange", pauseWhenHidden);
  }, []);

  function selectScene(index: number, pointerInput: boolean) {
    const now = performance.now();
    setAnimateScene(pointerInput && now - lastChange.current >= 240);
    lastChange.current = now;
    setActive(index);
    setPlaying(false);
    pendingSeek.current = scenes[index].at;
    if (video.current && video.current.readyState > 0) {
      video.current.currentTime = scenes[index].at;
      if (!reducedMotion) pendingSeek.current = null;
    }
  }

  function togglePlayback() {
    if (!playing && (!hasStarted.current || video.current?.ended || (pendingSeek.current ?? 0) >= 23.95)) {
      pendingSeek.current = 0;
      if (video.current && video.current.readyState > 0) { video.current.currentTime = 0; pendingSeek.current = null; }
      setActive(0);
    }
    if (!playing) hasStarted.current = true;
    setPlaying(value => !value);
  }

  function restart() {
    hasStarted.current = true;
    pendingSeek.current = 0;
    setAnimateScene(false);
    setActive(0);
    if (video.current && video.current.readyState > 0) { video.current.currentTime = 0; pendingSeek.current = null; }
    setPlaying(true);
  }

  return <section id="o-app" className="marketing-demo marketing-wrap" aria-labelledby="demo-title">
    <div className="demo-heading"><h2 id="demo-title">Deu vontade?<br /><span>Dê um HYPOU.</span></h2><p>Encontrou. Propôs. Bora combinar.<br />Conheça o caminho da sua próxima troca.</p></div>
    <div className="demo-experience demo-experience--film">
      <div className="demo-copy">
        <div className="demo-scenes" role="group" aria-label="Etapas da demonstração">{scenes.map((item, index) => <button key={item.action} type="button" className={`demo-scene ${active === index ? "is-active" : ""}`} aria-label={`${item.action}: ${item.title}`} aria-pressed={active === index} aria-controls="demo-screen" onClick={event => selectScene(index, event.detail > 0)}><span>0{index + 1}</span>{item.action}<ArrowUpRight size={17} aria-hidden="true" /></button>)}</div>
        <div className="demo-progress" role="progressbar" aria-label="Etapa da demonstração" aria-valuemin={1} aria-valuemax={3} aria-valuenow={active + 1}>{scenes.map((item, index) => <span key={item.action} className={index <= active ? "is-complete" : undefined} data-animate={!reducedMotion && animateScene}><span /></span>)}</div>
        <motion.div className="demo-scene-copy" key={scene.action} aria-live="polite" aria-atomic="true" initial={reducedMotion || !animateScene ? false : { transform: "translateX(12px)", opacity: .6 }} animate={{ transform: "translateX(0px)", opacity: 1 }} transition={{ duration: reducedMotion || !animateScene ? 0 : .24, ease: marketingEase }}><p className="demo-word">{scene.word}</p><h3>{scene.title}</h3><p className="demo-description">{scene.description}</p></motion.div>
      </div>
      <div className="demo-player">
        <div className="demo-stage demo-stage--film"><div className="demo-stage-ring" aria-hidden="true" /><div ref={filmViewport} className="demo-film" id="demo-screen" role="region" aria-label={`Demonstração: ${scene.action}`}>
          {!failedVideo && (!reducedMotion || playing)
            ? <video ref={captureVideo} src={source} poster={scene.image} muted={muted} playsInline preload="metadata" aria-label={scene.alt} onLoadedMetadata={() => { if (pendingSeek.current !== null && video.current) { video.current.currentTime = pendingSeek.current; pendingSeek.current = null; } }} onTimeUpdate={() => {
              const time = video.current?.currentTime ?? 0;
              const next = time >= 15.2 ? 2 : time >= 6.7 ? 1 : 0;
              setActive(old => old === next ? old : next);
            }} onEnded={() => setPlaying(false)} onError={() => { setFailedVideo(true); setPlaying(false); }} />
            : <img src={scene.image} alt={scene.alt} width="532" height="1152" loading="lazy" />}
        </div></div>
        <div className="demo-controls demo-film-controls">
          {!failedVideo && <>
            <button type="button" className="demo-playback" aria-label={playing ? "Pausar demonstração" : "Reproduzir demonstração"} onClick={togglePlayback}>
              {playing ? <Pause size={18} aria-hidden="true" /> : <Play size={18} aria-hidden="true" />}
              <span className="demo-control-label" aria-hidden="true">{playing ? "Pausar demonstração" : "Reproduzir demonstração"}</span>
              <span className="demo-control-label--compact" aria-hidden="true">{playing ? "Pausar" : "Reproduzir"}</span>
            </button>
            <button className={`demo-sound${soundBlocked ? " demo-sound--prompt" : ""}`} type="button" aria-label={muted ? "Ativar som do vídeo" : "Silenciar vídeo"} aria-pressed={!muted} onClick={() => { setMuted(value => !value); if (soundBlocked) setPlaying(true); setSoundBlocked(false); }}>
              {muted ? <VolumeX size={18} aria-hidden="true" /> : <Volume2 size={18} aria-hidden="true" />}
              {soundBlocked && <><span className="demo-control-label" aria-hidden="true">Ativar som</span><span className="demo-control-label--compact" aria-hidden="true">Som</span></>}
            </button>
            <button className="demo-sound" type="button" aria-label="Reproduzir desde o início" onClick={restart}><RotateCcw size={18} aria-hidden="true" /></button>
          </>}
          {failedVideo && <p className="demo-media-error" role="status">O vídeo não carregou. Continue pelas telas do app.</p>}
        </div>
        <p className="demo-caption">Assista à troca acontecer. Vídeo de 24 segundos.</p>
      </div>
      <div className="demo-counter" aria-hidden="true"><strong>0{active + 1}</strong><span>/ 03</span></div>
    </div>
  </section>;
}
