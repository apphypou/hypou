import type { ReactNode } from "react";
import { Capacitor } from "@capacitor/core";
import DocumentLayout from "@/components/landing/DocumentLayout";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import MarketingRoutes from "@/routes/MarketingRoutes";
import { APP_STORE_URL, PLAY_STORE_URL } from "@/config/storeLinks";

vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <div data-testid="native-shell">{children}</div> }));

const open = (route: string) => render(<MemoryRouter initialEntries={[route]}><MarketingRoutes /></MemoryRouter>);
beforeEach(() => {
  vi.spyOn(window, "scrollTo").mockImplementation(() => {});
  vi.stubGlobal("IntersectionObserver", class { observe() {} disconnect() {} });
  vi.spyOn(HTMLMediaElement.prototype, "pause").mockImplementation(() => {});
});
afterEach(() => { cleanup(); vi.restoreAllMocks(); vi.unstubAllGlobals(); });

describe("Site público de download", () => {
  it("abre com o aplicativo real, lojas e Android claramente em breve", async () => {
    open("/");
    expect(await screen.findByRole("heading", { level: 1, name: /parou de usar.*bora trocar/i })).toBeInTheDocument();
    const apple = screen.getAllByRole("link", { name: /baixar hypou na app store/i });
    expect(apple.length).toBeGreaterThanOrEqual(2);
    for (const link of apple) {
      expect(link).toHaveAttribute("href", "https://apps.apple.com/br/app/hypou/id6776126504");
      expect(link).toHaveAttribute("rel", "noopener noreferrer");
    }
    expect(APP_STORE_URL).toContain("6776126504");
    expect(PLAY_STORE_URL).toBeNull();
    for (const link of screen.getAllByRole("link", { name: /avise-me.*android/i })) {
      expect(link).toHaveAttribute("href", "/teste");
      expect(link).toHaveTextContent(/google play em breve/i);
    }
    expect(screen.getByRole("img", { name: /tela real do hypou/i })).toHaveAttribute("src", "/marketing/lancha.webp");
    expect(document.querySelector('img[src="/marketing/trocas-hero.webp"]')).toBeNull();
    expect(screen.getByRole("link", { name: "Termos de uso" })).toHaveAttribute("href", "/termos");
  });

  it("permite escolher uma etapa e pausar ou retomar a demonstração", async () => {
    open("/baixar");
    await screen.findByRole("heading", { level: 1 });
    fireEvent.click(screen.getByRole("button", { name: /ofereça o que você tem/i }));
    expect(screen.getByRole("region", { name: "Demonstração: Propor" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /ofereça o que você tem/i })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("button", { name: "Reproduzir demonstração" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Reproduzir demonstração" }));
    expect(screen.getByRole("button", { name: "Pausar demonstração" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: /deu certo/i }));
    expect(screen.getByRole("img", { name: /conversa após uma proposta aceita/i })).toBeInTheDocument();
    expect([...document.querySelectorAll('main > section')].map(e => e.getAttribute('aria-labelledby'))).toEqual(["hero-title", "demo-title", "como-funciona", "safety-title", "duvidas", "baixar"]);
  });

  it("mantém a demonstração estática quando o usuário reduz movimento", async () => {
    vi.spyOn(window, "matchMedia").mockReturnValue({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() } as unknown as MediaQueryList);
    open("/");
    await screen.findByRole("heading", { level: 1 });
    expect(screen.getByRole("button", { name: "Reproduzir demonstração" })).toBeInTheDocument();
    expect(document.querySelector('video')).toBeNull();
    expect(screen.getByRole("img", { name: /explorar fotos de um anúncio/i })).toBeInTheDocument();
  });

  it("mantém o shell nativo dos documentos dentro do Capacitor", () => {
    vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(true);
    render(<DocumentLayout><p>Documento do app</p></DocumentLayout>);
    expect(screen.getByTestId("native-shell")).toHaveTextContent("Documento do app");
  });

  it("abre o caminho de exclusão a partir da privacidade com o shell público", async () => {
    open("/privacidade");
    await screen.findByRole("heading", { name: "Política de Privacidade" });
    fireEvent.click(screen.getByRole("link", { name: /solicitar exclusão da conta ou dos dados/i }));
    expect(await screen.findByRole("heading", { name: "Excluir conta e dados do Hypou" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Solicitar por e-mail" })).toHaveAttribute("href", expect.stringContaining("mailto:hypouapp@gmail.com"));
    expect(screen.getAllByRole("navigation", { name: "Navegação principal" }).length).toBeGreaterThan(0);
    expect(screen.queryByTestId("native-shell")).not.toBeInTheDocument();
    expect(screen.queryByText(/exclusão solicitada/i)).not.toBeInTheDocument();
  });
});

  it("opens shared profiles in the public shell without rendering private app screens", async () => {
    open("/usuario/00000000-0000-4000-8000-000000000001");
    expect(await screen.findByRole("heading", { name: "Conheça este perfil no HYPOU." })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Abrir perfil no HYPOU" })).toHaveAttribute("href", "hypou://usuario/00000000-0000-4000-8000-000000000001");
    expect(screen.queryByTestId("native-shell")).not.toBeInTheDocument();
  });

  it("offers to open a shared listing directly in the app", async () => {
    const id = "00000000-0000-4000-8000-000000000001";
    open(`/item/${id}`);
    expect(await screen.findByRole("link", { name: "Abrir anúncio no HYPOU" })).toHaveAttribute("href", `hypou://item/${id}`);
    expect(screen.queryByTestId("native-shell")).not.toBeInTheDocument();
  });
