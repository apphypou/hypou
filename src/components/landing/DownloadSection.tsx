import { motion } from "framer-motion";
import { Repeat2 } from "lucide-react";
import StoreBadge from "./StoreBadge";
import { APP_STORE_URL, PLAY_STORE_URL } from "@/config/storeLinks";
import { marketingEase, useMarketingMotion } from "./marketingMotion";

export default function DownloadSection() {
  const { reducedMotion } = useMarketingMotion();
  return <section className="marketing-download" id="baixar" aria-labelledby="download-title"><div className="marketing-wrap download-inner">
    <motion.div className="download-mark" aria-hidden="true" initial={false} style={{ transform: "rotate(-12deg)" }} whileInView={{ transform: reducedMotion ? "rotate(-12deg)" : "rotate(168deg)" }} viewport={{ once: true, amount: .8 }} transition={{ duration: reducedMotion ? 0 : .6, ease: marketingEase }}><Repeat2 /></motion.div>
    <motion.h2 id="download-title" initial={false} whileInView={{ transform: "translateY(0px)" }} style={{ transform: reducedMotion ? "none" : "translateY(12px)" }} viewport={{ once: true, amount: .5 }} transition={{ duration: reducedMotion ? 0 : .45, ease: marketingEase }}>Seu próximo achado<br />começa <span>aqui.</span></motion.h2>
    <div className="store-links"><StoreBadge store="apple" href={APP_STORE_URL} /><StoreBadge store="google" href={PLAY_STORE_URL} /></div><p className="download-note">Disponível para iPhone e Android.</p>
  </div></section>;
}
