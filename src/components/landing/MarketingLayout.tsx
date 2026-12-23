import { useEffect, useRef, useState } from "react";
import { Link, Outlet, useLocation } from "react-router-dom";
import { ArrowUpRight, Menu, X } from "lucide-react";
import { motion } from "framer-motion";
import LandingFooter from "./LandingFooter";
import { MarketingMotionContext, useSystemReducedMotion } from "./marketingMotion";
import "@/pages/Baixar.css";

const titles: Record<string, string> = {
  "/termos": "Termos de uso — HYPOU",
  "/privacidade": "Privacidade — HYPOU",
  "/excluir-conta": "Excluir conta e dados — HYPOU",
};

export default function MarketingLayout() {
  const { pathname, hash } = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [animateMenu, setAnimateMenu] = useState(false);
  const [menuPresent, setMenuPresent] = useState(false);
  const [activeSection, setActiveSection] = useState("");
  const reducedMotion = useSystemReducedMotion();
  const menuButton = useRef<HTMLButtonElement>(null);
  const home = pathname === "/" || pathname === "/baixar";
  const anchor = (id: string) => `${home ? "" : "/"}#${id}`;
  const navigationLinks = (mobile = false) => <>
    <a href={anchor("o-app")} tabIndex={mobile && !menuOpen ? -1 : undefined} aria-current={home && activeSection === "o-app" ? "location" : undefined}>Veja na prática</a>
    <a href={anchor("como-funciona")} tabIndex={mobile && !menuOpen ? -1 : undefined} aria-current={home && activeSection === "como-funciona" ? "location" : undefined}>Como funciona</a>
    <a href={anchor("duvidas")} tabIndex={mobile && !menuOpen ? -1 : undefined} aria-current={home && activeSection === "duvidas" ? "location" : undefined}>Dúvidas</a>
  </>;

  useEffect(() => {
    document.title = titles[pathname] ?? "HYPOU — Parou de usar? Bora trocar.";
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView?.();
    else window.scrollTo(0, 0);
  }, [pathname, hash]);

  useEffect(() => {
    if (!home) return;
    let frame = 0;
    const update = () => {
      frame = 0;
      let current = "";
      for (const id of ["o-app", "como-funciona", "duvidas", "baixar"]) {
        if ((document.getElementById(id)?.getBoundingClientRect().top ?? Infinity) <= window.innerHeight * .45) current = id;
      }
      setActiveSection(current);
    };
    const schedule = () => { if (!frame) frame = requestAnimationFrame(update); };
    update();
    window.addEventListener("scroll", schedule, { passive: true });
    window.addEventListener("resize", schedule);
    return () => { cancelAnimationFrame(frame); window.removeEventListener("scroll", schedule); window.removeEventListener("resize", schedule); };
  }, [home, pathname]);

  return <MarketingMotionContext.Provider value={{ reducedMotion }}><div className={`dark hypou-marketing${reducedMotion ? " motion-reduced" : ""}`}>
    <a className="marketing-skip" href="#conteudo">Pular para o conteúdo</a>
    <header className={`marketing-header${menuOpen ? " menu-is-open" : ""}`} onKeyDown={(event) => {
      if (event.key === "Escape" && menuOpen) {
        setAnimateMenu(false);
        setMenuOpen(false);
        menuButton.current?.focus();
      }
    }}>
      <div className="marketing-wrap marketing-nav">
        <a className="marketing-logo" href={home ? "#conteudo" : "/"} aria-label="HYPOU — início"><img src="/logo-hypou.png" alt="HYPOU" width="1608" height="613" /></a>
        <nav className="marketing-desktop-navigation" aria-label="Navegação principal">{navigationLinks()}</nav>
        <a className="marketing-button marketing-button--small" href={anchor("baixar")} aria-current={home && activeSection === "baixar" ? "location" : undefined} onClick={() => setMenuOpen(false)}>Baixe o app <ArrowUpRight size={17} aria-hidden="true" /></a>
        <button ref={menuButton} className="marketing-menu-toggle" type="button" aria-label={menuOpen ? "Fechar menu" : "Abrir menu"} aria-expanded={menuOpen} aria-controls="marketing-navigation" onClick={event => { setAnimateMenu(event.detail > 0); if (!menuOpen) setMenuPresent(true); setMenuOpen(!menuOpen); }}>{menuOpen ? <X size={22} aria-hidden="true" /> : <Menu size={22} aria-hidden="true" />}</button>
        <motion.nav id="marketing-navigation" className="marketing-mobile-navigation" data-open={menuOpen} data-present={menuPresent || menuOpen} hidden={!menuOpen && (!menuPresent || !animateMenu || reducedMotion)} aria-hidden={!menuOpen} aria-label="Navegação principal" initial={false} animate={{ opacity: menuOpen ? 1 : 0, transform: menuOpen || reducedMotion ? "translateY(0px) scale(1)" : "translateY(-8px) scale(.98)" }} transition={{ duration: reducedMotion || !animateMenu ? 0 : menuOpen ? .22 : .14, ease: [.32, .72, 0, 1] }} onAnimationComplete={() => { if (!menuOpen) setMenuPresent(false); }} onClick={() => setMenuOpen(false)}>{navigationLinks(true)}</motion.nav>
      </div>
    </header>
    <Outlet />
    {!home && <div className="marketing-wrap public-back"><Link to="/">← Voltar para o HYPOU</Link></div>}
    <LandingFooter />
  </div></MarketingMotionContext.Provider>;
}
