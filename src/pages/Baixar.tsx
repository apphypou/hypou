import { useEffect } from "react";
import { useLocation } from "react-router-dom";
import { Check, MapPin, MessageCircle, Plus, ShieldCheck } from "lucide-react";
import MarketingHero from "@/components/landing/MarketingHero";
import ItemShowcase from "@/components/landing/ItemShowcase";
import WishlistFeature from "@/components/landing/WishlistFeature";
import HowItWorks from "@/components/landing/HowItWorks";
import MarketingFaq from "@/components/landing/MarketingFaq";
import DownloadSection from "@/components/landing/DownloadSection";
import ProductDemo from "@/components/landing/ProductDemo";
export default function Baixar() {
  const { hash } = useLocation();
  // The route is lazy-loaded, so its anchors may not exist on the first render.
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView();
  }, [hash]);

  return <main id="conteudo" tabIndex={-1}>
    <MarketingHero />
    <section className="possibilities marketing-wrap" aria-labelledby="possibilities-title">
      <div className="possibilities-heading"><h2 id="possibilities-title">O que está parado aí<br />pode ser <span>o próximo achado.</span></h2><p>Encontre seu próximo achado e faça uma proposta com o que você já tem.</p></div>
      <div className="category-line" aria-label="Categorias de itens"><span>Tecnologia</span><Plus aria-hidden="true" /><span>Moda</span><Plus aria-hidden="true" /><span>Casa</span><Plus aria-hidden="true" /><span>Esportes</span><Plus aria-hidden="true" /><span>E muito mais</span></div>
      <ItemShowcase />
    </section>
    <ProductDemo />
    <HowItWorks />
    <WishlistFeature />
    <section className="marketing-safety" aria-labelledby="safety-title"><div className="marketing-wrap safety-inner"><div className="safety-heading"><ShieldCheck aria-hidden="true" /><h2 id="safety-title">Uma boa troca<br />começa <span>no cuidado.</span></h2></div><ul><li><MapPin aria-hidden="true" /><span>Prefira um local público para o encontro.</span><Check size={17} aria-hidden="true" /></li><li><ShieldCheck aria-hidden="true" /><span>Confira os itens e os detalhes antes de concluir.</span><Check size={17} aria-hidden="true" /></li><li><MessageCircle aria-hidden="true" /><span>Combine pelo chat. Algo estranho? Bloqueie ou denuncie no app.</span><Check size={17} aria-hidden="true" /></li></ul></div></section>
    <MarketingFaq />
    <DownloadSection />
  </main>;
}
