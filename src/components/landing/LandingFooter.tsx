import { Link, useLocation } from "react-router-dom";
import { ArrowUpRight } from "lucide-react";

export default function LandingFooter() {
  const { pathname } = useLocation();
  const home = pathname === "/" || pathname === "/baixar";
  return <footer className="marketing-footer marketing-wrap">
    <div className="footer-top"><div><a className="marketing-logo" href={home ? "#conteudo" : "/"} aria-label="HYPOU — início"><img src="/logo-hypou.png" alt="HYPOU" width="1608" height="613" /></a><p>Troque o que está parado.<br />Abra espaço para novas histórias.</p></div><a className="marketing-text-link" href="https://instagram.com/hypou.app" target="_blank" rel="noopener noreferrer">Acompanhe no Instagram <ArrowUpRight size={17} aria-hidden="true" /></a></div>
    <div className="footer-bottom"><span>© {new Date().getFullYear()} HYPOU. Feito no Brasil.</span><nav aria-label="Informações e contato"><Link to="/termos">Termos de uso</Link><Link to="/privacidade">Privacidade</Link><a href="mailto:hypouapp@gmail.com">Fale com a gente</a><Link to="/excluir-conta">Excluir conta</Link><Link to="/teste">Android em breve</Link></nav></div>
  </footer>;
}
