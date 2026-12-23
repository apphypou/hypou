import { Link, useLocation } from "react-router-dom";
import { ArrowUpRight } from "lucide-react";
import { PLAY_STORE_URL } from "@/config/storeLinks";

export default function LandingFooter() {
  const { pathname } = useLocation();
  const home = pathname === "/" || pathname === "/baixar";
  return <footer className="marketing-footer marketing-wrap">
    <div className="footer-top"><p>Troque o que está parado.<br />Abra espaço para novas histórias.</p><a className="marketing-text-link" href="https://www.instagram.com/hypouapp/" target="_blank" rel="noopener noreferrer">Acompanhe no Instagram <ArrowUpRight size={17} aria-hidden="true" /></a></div>
    <a className="footer-wordmark" href={home ? "#conteudo" : "/"} aria-label="HYPOU — início">Hypou<ArrowUpRight aria-hidden="true" /></a>
    <div className="footer-bottom"><span>© {new Date().getFullYear()} HYPOU. Feito no Brasil.</span><nav aria-label="Informações e contato"><Link to="/termos">Termos de uso</Link><Link to="/privacidade">Privacidade</Link><a href="mailto:hypouapp@gmail.com">Fale com a gente</a><Link to="/excluir-conta">Excluir conta</Link><a href={PLAY_STORE_URL} target="_blank" rel="noopener noreferrer">Google Play</a></nav></div>
  </footer>;
}
