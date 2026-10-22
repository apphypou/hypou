import { useEffect, useRef, useState } from "react";
import { Link, Outlet, useLocation } from "react-router-dom";
import { ArrowUpRight, Menu, X } from "lucide-react";
import LandingFooter from "./LandingFooter";
import "@/pages/Baixar.css";

const titles: Record<string, string> = {
  "/teste": "Android em breve — HYPOU",
  "/termos": "Termos de uso — HYPOU",
  "/privacidade": "Privacidade — HYPOU",
  "/excluir-conta": "Excluir conta e dados — HYPOU",
};

export default function MarketingLayout() {
  const { pathname, hash } = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuButton = useRef<HTMLButtonElement>(null);
  const home = pathname === "/" || pathname === "/baixar";
  const anchor = (id: string) => `${home ? "" : "/"}#${id}`;
  const navigationLinks = <>
    <a href={anchor("o-app")}>Veja na prática</a>
    <a href={anchor("como-funciona")}>Como funciona</a>
    <a href={anchor("duvidas")}>Dúvidas</a>
  </>;

  useEffect(() => {
    document.title = titles[pathname] ?? "HYPOU — Parou de usar? Bora trocar.";
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView?.();
    else window.scrollTo(0, 0);
  }, [pathname, hash]);

  return <div className="dark hypou-marketing">
    <a className="marketing-skip" href="#conteudo">Pular para o conteúdo</a>
    <header className="marketing-header" onKeyDown={(event) => {
      if (event.key === "Escape" && menuOpen) {
        setMenuOpen(false);
        menuButton.current?.focus();
      }
    }}>
      <div className="marketing-wrap marketing-nav">
        <a className="marketing-logo" href={home ? "#conteudo" : "/"} aria-label="HYPOU — início"><img src="/logo-hypou.png" alt="HYPOU" width="1608" height="613" /></a>
        <nav className="marketing-desktop-navigation" aria-label="Navegação principal">{navigationLinks}</nav>
        <a className="marketing-button marketing-button--small" href={anchor("baixar")} onClick={() => setMenuOpen(false)}>Baixe o app <ArrowUpRight size={17} aria-hidden="true" /></a>
        <button ref={menuButton} className="marketing-menu-toggle" type="button" aria-label={menuOpen ? "Fechar menu" : "Abrir menu"} aria-expanded={menuOpen} aria-controls="marketing-navigation" onClick={() => setMenuOpen(!menuOpen)}>{menuOpen ? <X size={22} aria-hidden="true" /> : <Menu size={22} aria-hidden="true" />}</button>
        <nav id="marketing-navigation" className="marketing-mobile-navigation" data-open={menuOpen} aria-label="Navegação principal" onClick={() => setMenuOpen(false)}>{navigationLinks}</nav>
      </div>
    </header>
    <Outlet />
    {!home && <div className="marketing-wrap public-back"><Link to="/">← Voltar para o HYPOU</Link></div>}
    <LandingFooter />
  </div>;
}
