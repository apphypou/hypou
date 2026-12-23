import { useRef, useState } from "react";
import { motion, useMotionValueEvent, useScroll, useTransform } from "framer-motion";
import { Camera, MessageCircle, Repeat2 } from "lucide-react";
import { useMarketingMotion } from "./marketingMotion";

const steps = [
  { title: "Cadastre seu item.", text: "Capriche nas fotos, conte os detalhes e informe o valor para a troca.", icon: Camera },
  { title: "Encontre uma troca.", text: "Explore os anúncios e faça uma proposta com o que você tem.", icon: Repeat2 },
  { title: "Negocie no chat.", text: "Proposta aceita? Negociem e acertem os detalhes da troca.", icon: MessageCircle },
];

export default function HowItWorks() {
  const list = useRef<HTMLOListElement>(null);
  const [active, setActive] = useState(0);
  const current = useRef(0);
  const { reducedMotion } = useMarketingMotion();
  const { scrollYProgress } = useScroll({ target: list, offset: ["start 45%", "end 45%"] });
  const transform = useTransform(scrollYProgress, progress => `scaleY(${Math.max(.02, progress)})`);
  useMotionValueEvent(scrollYProgress, "change", progress => {
    const next = Math.min(2, Math.floor(progress * 3));
    if (next !== current.current) { current.current = next; setActive(next); }
  });
  return <section className="marketing-steps marketing-wrap" id="como-funciona" aria-labelledby="steps-title">
    <div className="steps-intro"><div className="steps-symbol" aria-hidden="true"><Repeat2 /></div><h2 id="steps-title">Sua próxima troca.<br /><span>Em três passos.</span></h2><p>Novas possibilidades para o que você já tem.</p></div>
    <div className="steps-path"><span className="steps-rail" aria-hidden="true"><motion.span style={{ transform: reducedMotion ? "scaleY(1)" : transform }} /></span><ol ref={list} className="steps-list">{steps.map(({ title, text, icon: Icon }, index) => <li key={title} className={active === index ? "is-current" : undefined}><span className="step-number">0{index + 1}</span><div><h3>{title}</h3><p>{text}</p></div><Icon className="step-icon" size={24} aria-hidden="true" /></li>)}</ol></div>
  </section>;
}
