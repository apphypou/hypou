import { ArrowDown, ArrowUpRight, Camera, MapPin, MessageCircle, Plus, Repeat2, ShieldCheck } from "lucide-react";
import StoreBadge from "@/components/landing/StoreBadge";
import ProductDemo from "@/components/landing/ProductDemo";
import { APP_STORE_URL, PLAY_STORE_URL } from "@/config/storeLinks";

const steps = [
  { title: "Cadastre seu item.", text: "Capriche nas fotos, conte os detalhes e informe o valor para a troca.", icon: Camera },
  { title: "Encontre uma troca.", text: "Explore os anúncios e faça uma proposta com o que você tem.", icon: Repeat2 },
  { title: "Negocie no chat.", text: "Proposta aceita? Negociem e acertem os detalhes da troca.", icon: MessageCircle },
];
const questions = [
  { question: "O que é o HYPOU?", answer: "É um aplicativo para trocar itens com outras pessoas. Você cadastra o que tem, encontra algo de que gosta e envia uma proposta." },
  { question: "Encontre o que deseja!", answer: "Cadastre no HYPOU o item que você deseja encontrar. Quando alguém anunciar esse item, você recebe uma notificação e pode fazer uma proposta com o que já tem." },
  { question: "Como o valor dos itens é definido?", answer: "Você informa o valor do seu item. O aplicativo pode sugerir um preço com apoio de IA para ajudar na comparação. Essa sugestão é uma referência; os detalhes são combinados entre as pessoas." },
  { question: "Quando posso conversar com a outra pessoa?", answer: "O chat da troca fica disponível depois que a proposta é aceita. É por lá que vocês combinam os detalhes e o encontro." },
  { question: "Já posso baixar no Android?", answer: PLAY_STORE_URL ? "Sim. Use o botão Google Play desta página para baixar o HYPOU no seu Android." : "O HYPOU está aguardando publicação na Google Play. Use “Avise-me quando chegar” para cadastrar seu interesse. No iPhone, o aplicativo já está disponível na App Store." },
];

function DownloadLinks() {
  return <div className="store-links"><StoreBadge store="apple" href={APP_STORE_URL} /><StoreBadge store="google" href={PLAY_STORE_URL} /></div>;
}

export default function Baixar() {
  return <main id="conteudo" tabIndex={-1}>
    <section className="marketing-hero marketing-wrap" aria-labelledby="hero-title">
      <div className="hero-copy">
        <h1 id="hero-title">Parou de usar?<br /><span>Bora trocar.</span></h1>
        <p className="hero-description">O app para trocar seus itens<br className="desktop-break" /> por novos achados.</p>
        <DownloadLinks />
        <a className="hero-watch" href="#o-app">Veja uma troca acontecer <ArrowDown size={17} aria-hidden="true" /></a>
      </div>
      <div className="hero-stage" aria-label="Conheça o aplicativo HYPOU">
        <div className="hero-shape" aria-hidden="true" />
        <svg className="hero-swoosh" viewBox="0 0 500 540" fill="none" aria-hidden="true"><path d="M45 240C-45 510 390 590 465 270" stroke="currentColor" strokeWidth="2" strokeDasharray="7 9" /><path d="m449 281 17-18 10 23" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" /></svg>
        <div className="marketing-phone hero-phone"><img src="/marketing/lancha.webp" alt="Tela real do HYPOU com o anúncio de uma lancha para troca" width="660" height="1434" loading="eager" /></div>
        <img className="hero-headphones" src="/marketing/fone-recortado.webp" alt="" aria-hidden="true" width="700" height="700" />
      </div>
    </section>

    <div className="category-ribbon" aria-label="Categorias de itens"><div className="marketing-wrap"><span>Tecnologia</span><Plus aria-hidden="true" /><span>Moda</span><Plus aria-hidden="true" /><span>Casa</span><Plus aria-hidden="true" /><span>Esportes</span><Plus aria-hidden="true" /><span>E muito mais</span></div></div>

    <ProductDemo />

    <section className="marketing-steps marketing-wrap" aria-labelledby="como-funciona">
      <div className="section-heading"><p className="marketing-eyebrow">SIMPLES DE COMEÇAR.</p><h2 id="como-funciona">Sua próxima troca.<br /><span>Em três passos.</span></h2><p className="section-description">Encontre seu próximo achado. Faça uma proposta. Dê uma nova história ao que estava parado.</p></div>
      <div className="steps-grid">{steps.map(({ title, text, icon: Icon }, i) => <article key={title} className="marketing-step"><div className="step-number"><span>0{i + 1}</span><Icon size={23} aria-hidden="true" /></div><h3>{title}</h3><p>{text}</p></article>)}</div>
    </section>

    <section className="marketing-safety" aria-labelledby="safety-title"><div className="marketing-wrap safety-inner"><div><p className="marketing-eyebrow">COMBINE BEM. TROQUE COM CALMA.</p><h2 id="safety-title">Uma boa troca<br />começa no cuidado.</h2></div><ul><li><MapPin aria-hidden="true" /><span>Prefira um local público para o encontro.</span></li><li><ShieldCheck aria-hidden="true" /><span>Confira os itens e os detalhes antes de concluir.</span></li><li><MessageCircle aria-hidden="true" /><span>Combine pelo chat. Algo estranho? Bloqueie ou denuncie no app.</span></li></ul></div></section>

    <section className="marketing-faq marketing-wrap" aria-labelledby="duvidas"><div className="section-heading"><p className="marketing-eyebrow">ANTES DO PRIMEIRO HYPOU.</p><h2 id="duvidas">Ficou alguma<br /><span>dúvida?</span></h2></div><div className="faq-list">{questions.map(({ question, answer }) => <details key={question}><summary>{question}<Plus size={20} aria-hidden="true" /></summary><p>{answer}</p></details>)}</div></section>

    <section className="marketing-download marketing-wrap" aria-labelledby="baixar"><div className="download-inner"><Repeat2 className="download-symbol" size={42} aria-hidden="true" /><p className="marketing-eyebrow">MENOS COISAS PARADAS. MAIS POSSIBILIDADES.</p><h2 id="baixar">Seu próximo achado<br /><span>começa aqui.</span></h2><DownloadLinks /><p className="download-note">Disponível para iPhone. Google Play em breve.</p><a className="marketing-text-link" href="#conteudo">Bora dar um HYPOU? <ArrowUpRight size={17} aria-hidden="true" /></a></div></section>
  </main>;
}
