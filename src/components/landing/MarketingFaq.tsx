import { useState } from "react";
import * as Accordion from "@radix-ui/react-accordion";
import { motion } from "framer-motion";
import { ArrowUpRight, Plus } from "lucide-react";
import { marketingEase, useMarketingMotion } from "./marketingMotion";

const questions = [
  { question: "O que é o HYPOU?", answer: "É um aplicativo para trocar itens com outras pessoas. Você cadastra o que tem, encontra algo de que gosta e envia uma proposta." },
  { question: "Como o valor dos itens é definido?", answer: "Você informa o valor do seu item. O aplicativo pode sugerir um preço com apoio de IA para ajudar na comparação. Essa sugestão é uma referência; os detalhes são combinados entre as pessoas." },
  { question: "Quando posso negociar com a outra pessoa?", answer: "O chat da troca fica disponível depois que a proposta é aceita. É por lá que vocês combinam os detalhes e o encontro." },
  { question: "Já posso baixar no Android?", answer: "Sim. Use o botão Google Play desta página para baixar o HYPOU no seu Android." },
];

export default function MarketingFaq() {
  const [open, setOpen] = useState<string[]>([]);
  const [animate, setAnimate] = useState(false);
  const { reducedMotion } = useMarketingMotion();
  const duration = reducedMotion || !animate ? 0 : .16;
  return <section className="marketing-faq marketing-wrap" id="duvidas" aria-labelledby="faq-title"><div className="faq-heading"><h2 id="faq-title">Vamos tirar<br /><span>suas dúvidas.</span></h2><a className="marketing-text-link" href="mailto:hypouapp@gmail.com">Fale com a gente <ArrowUpRight size={18} aria-hidden="true" /></a></div>
    <Accordion.Root className="faq-list" type="multiple" value={open} onValueChange={setOpen}>{questions.map(({ question, answer }, index) => {
      const value = String(index);
      const expanded = open.includes(value);
      return <Accordion.Item className="faq-item" value={value} key={question}><Accordion.Header><Accordion.Trigger className="faq-trigger" data-animate={animate && !reducedMotion} onClick={event => setAnimate(event.detail > 0)}>{question}<Plus size={22} aria-hidden="true" /></Accordion.Trigger></Accordion.Header><Accordion.Content forceMount asChild><motion.div className="faq-answer" aria-hidden={!expanded} style={{ height: expanded ? "auto" : 0 }} initial={false} animate={{ opacity: expanded ? 1 : 0 }} transition={{ duration, ease: marketingEase }}><p>{answer}</p></motion.div></Accordion.Content></Accordion.Item>;
    })}</Accordion.Root>
  </section>;
}
