import { useRef } from "react";
import { motion, useScroll, useTransform } from "framer-motion";
import { ArrowDown, Repeat2 } from "lucide-react";
import StoreBadge from "./StoreBadge";
import { APP_STORE_URL, PLAY_STORE_URL } from "@/config/storeLinks";
import { useMarketingCompactLayout, useMarketingMotion } from "./marketingMotion";

export default function MarketingHero() {
  const section = useRef<HTMLElement>(null);
  const { reducedMotion } = useMarketingMotion();
  const compact = useMarketingCompactLayout();
  const { scrollYProgress } = useScroll({ target: section, offset: ["start start", "end start"] });
  const phoneTransform = useTransform(scrollYProgress, [0, 1], ["translateY(0px) rotate(8deg)", `translateY(-${compact ? 24 : 64}px) rotate(0deg)`]);
  const itemTransform = useTransform(scrollYProgress, [0, 1], ["translateY(0px) rotate(-14deg)", `translateY(${compact ? 16 : 48}px) rotate(0deg)`]);

  return <section ref={section} className="premium-hero" aria-labelledby="hero-title">
    <div className="marketing-wrap hero-grid">
      <div className="hero-copy">
        <h1 id="hero-title" className="hero-title"><span>Parou</span><span>de usar?</span><span className="hero-title-accent">Bora trocar<span className="hero-period">.</span></span></h1>
        <div className="hero-bottom">
          <p>O app para trocar o que você tem<br className="desktop-break" /> por algo que você quer.</p>
          <div className="hero-download"><StoreBadge store="apple" href={APP_STORE_URL} /><StoreBadge store="google" href={PLAY_STORE_URL} /></div>
        </div>
      </div>
      <div className="hero-art" aria-label="O HYPOU na prática">
        <div className="hero-geometry" aria-hidden="true"><div className="hero-disc"><span /><span /></div><div className="hero-orbit" /></div>
        <div className="hero-depth-layer">
        <motion.div className="hero-handset marketing-phone" style={reducedMotion ? undefined : { transform: phoneTransform }}>
          <img src="/marketing/lancha.webp" alt="Tela real do HYPOU com o anúncio de uma lancha para troca" width="660" height="1434" loading="eager" />
        </motion.div>
        <motion.img className="hero-item" src="/marketing/fone-recortado.webp" alt="" width="700" height="700" aria-hidden="true" style={reducedMotion ? undefined : { transform: itemTransform }} />
        </div>
        <div className="hero-exchange" aria-hidden="true"><Repeat2 size={26} /></div>
        <p className="hero-art-note">Novas possibilidades.<br /><strong>Mesmas coisas.</strong></p>
      </div>
    </div>
    <div className="marketing-wrap hero-foot"><a href="#o-app">Veja uma troca acontecer <span><ArrowDown size={18} aria-hidden="true" /></span></a><p>Menos coisas paradas.<br />Mais histórias para viver.</p><span className="hero-index" aria-hidden="true">DESLIZE PARA DESCOBRIR</span></div>
  </section>;
}
