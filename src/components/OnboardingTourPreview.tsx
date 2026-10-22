import { motion, useReducedMotion } from "framer-motion";
import { ArrowsLeftRight as ArrowLeftRight, CaretRight as ChevronRight, MapPin, ChatCircle as MessageCircle, Heart, X } from "@phosphor-icons/react";
import bike from "@/assets/bike-hero.png";
import headphones from "@/assets/headphones-hero.png";

export default function OnboardingTourPreview({ step }: { step: number }) {
  const reducedMotion = useReducedMotion();

  return (
    <div className="tour-preview" aria-hidden="true">
      <span className="tour-example">Demonstração</span>
      {step < 2 ? (
        <>
          <motion.div
            key={step}
            className="tour-item"
            animate={step === 1 && !reducedMotion ? { x: [0, 42, 0], rotate: [0, 7, 0] } : { x: 0, rotate: 0 }}
            transition={{ duration: 1.4, delay: 0.4, times: [0, 0.55, 1] }}
          >
            <img src={bike} alt="" className="tour-item-ambient" />
            <img src={bike} alt="" className="tour-item-photo" />
            <div className="tour-item-caption">
              <strong>Bicicleta mountain bike</strong>
              <div className="flex items-center gap-3"><span>R$ 1.200,00</span><span className="flex items-center text-[10px]">Detalhes <ChevronRight size={12} /></span></div>
              <span className="tour-location"><MapPin size={10} /> São Paulo, SP</span>
            </div>
          </motion.div>
          {step === 1 && (
            <div className="tour-reactions">
              <span className="swipe-action-button text-flop"><X size={21} weight="bold" /></span>
              <span className="swipe-action-button text-hype"><Heart size={21} weight="fill" /></span>
            </div>
          )}
        </>
      ) : (
        <div className="tour-proposal">
          <div className="flex items-center gap-2 border-b border-foreground/10 pb-3 text-xs font-semibold"><ArrowLeftRight size={16} className="text-primary" /> Proposta de troca</div>
          <div className="my-4 grid grid-cols-[1fr_auto_1fr] items-center gap-3">
            <div><img src={headphones} alt="" /><p>Você oferece</p><strong>Headphones</strong></div>
            <ArrowLeftRight size={18} className="text-primary" />
            <div><img src={bike} alt="" /><p>Você recebe</p><strong>Bicicleta</strong></div>
          </div>
          <div className="flex items-center gap-2 border-t border-foreground/10 pt-3 text-xs text-foreground/75"><MessageCircle size={16} /> Combine os detalhes pelo chat</div>
        </div>
      )}
    </div>
  );
}
