import type { ReactNode } from "react";
import { Capacitor } from "@capacitor/core";
import DocumentLayout from "@/components/landing/DocumentLayout";
import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import WishlistFeature from "@/components/landing/WishlistFeature";
import { MarketingMotionContext } from "@/components/landing/marketingMotion";
import MarketingRoutes from "@/routes/MarketingRoutes";
import "@/pages/Baixar";
import "@/pages/ExcluirConta";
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
  it("abre com o aplicativo real, links diretos para as duas lojas", async () => {
    open("/");
    expect(await screen.findByRole("heading", { level: 1, name: /parou de usar.*bora trocar/i })).toBeInTheDocument();
    const apple = screen.getAllByRole("link", { name: /baixar hypou na app store/i });
    expect(apple.length).toBeGreaterThanOrEqual(2);
    for (const link of apple) {
      expect(link).toHaveAttribute("href", "https://apps.apple.com/br/app/hypou/id6776126504");
      expect(link).toHaveAttribute("rel", "noopener noreferrer");
    }
    expect(screen.getByRole("region", { name: "Ainda não encontrou? O HYPOU te avisa." })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Quero encontrar meu próximo item" })).toHaveAttribute("href", "#baixar");
    expect(screen.queryByRole("button", { name: "Encontre o que deseja!" })).not.toBeInTheDocument();
    const wishesVideo = screen.getByLabelText("Vídeo demonstrativo: cadastrar um desejo e receber uma notificação");
    expect(wishesVideo).toHaveAttribute("loop");
    expect(wishesVideo).not.toHaveAttribute("controls");
    expect(wishesVideo).toHaveAttribute("role", "button");
    expect(document.querySelector(".wishlist-controls")).toBeNull();
    expect(wishesVideo).toHaveAttribute("playsinline");
    expect(wishesVideo).not.toHaveAttribute("autoplay");
    expect(APP_STORE_URL).toContain("6776126504");
    expect(PLAY_STORE_URL).toContain("id=app.hypou.mobile");
    const android = screen.getAllByRole("link", { name: /baixar hypou n[ao] google play/i });
    expect(android.length).toBeGreaterThanOrEqual(2);
    for (const link of android) {
      expect(link).toHaveAttribute("href", PLAY_STORE_URL);
      expect(link).toHaveAttribute("rel", "noopener noreferrer");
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
    expect(screen.getByRole("region", { name: "Demonstração: Negociar" }).querySelector("video")).toHaveAttribute("src", "/marketing/hypou-film-alpha.webm");
    expect([...document.querySelectorAll('main > section')].map(e => e.getAttribute('aria-labelledby'))).toEqual(["hero-title", "possibilities-title", "demo-title", "steps-title", "wishlist-title", "safety-title", "faq-title", "download-title"]);
    for (const id of ["o-app", "como-funciona", "duvidas", "baixar"]) expect(document.getElementById(id)).not.toBeNull();
  });

  it("mantém a demonstração estática quando o usuário reduz movimento", async () => {
    vi.spyOn(window, "matchMedia").mockReturnValue({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() } as unknown as MediaQueryList);
    open("/");
    await screen.findByRole("heading", { level: 1 });
    expect(screen.getByRole("button", { name: "Reproduzir demonstração" })).toBeInTheDocument();
    expect(document.querySelector('#demo-screen video')).toBeNull();
    expect(screen.getByRole("img", { name: /explorar fotos de um anúncio/i })).toBeInTheDocument();
    expect(screen.getByRole("img", { name: /explorar fotos de um anúncio/i })).toHaveAttribute("src", "/marketing/hypou-film-inicio.webp");
  });

  it("mantém o player e somente uma mídia ao trocar rapidamente de capítulo", async () => {
    open("/");
    await screen.findByRole("heading", { level: 1 });
    const frame = screen.getByRole("region", { name: "Demonstração: Explorar" });
    for (const label of [/ofereça o que você tem/i, /deu certo/i, /explore os achados/i]) {
      fireEvent.click(screen.getByRole("button", { name: label }), { detail: 1 });
      expect(document.getElementById("demo-screen")).toBe(frame);
      expect(frame.querySelectorAll("img, video")).toHaveLength(1);
    }
    expect(screen.getByRole("progressbar", { name: "Etapa da demonstração" })).toHaveAttribute("aria-valuenow", "1");
    expect(screen.getAllByRole("button", { name: /reproduzir demonstração/i })).toHaveLength(1);
  });

  it("usa o filme completo, busca o capítulo e mantém o som opcional", async () => {
    open("/");
    await screen.findByRole("heading", { level: 1 });
    const player = document.querySelector<HTMLVideoElement>("#demo-screen video")!;
    expect(player).toHaveAttribute("src", "/marketing/hypou-film-alpha.webm");
    expect(player).toHaveProperty("muted", true);
    Object.defineProperty(player, "readyState", { configurable: true, value: 1 });
    fireEvent.click(screen.getByRole("button", { name: /propor: ofereça/i }));
    expect(document.querySelector("#demo-screen video")).toBe(player);
    expect(player.currentTime).toBe(9);
    fireEvent.click(screen.getByRole("button", { name: /negociar: deu certo/i }));
    expect(player.currentTime).toBe(18);
    fireEvent.click(screen.getByRole("button", { name: "Ativar som do vídeo" }));
    expect(player).toHaveProperty("muted", false);
    fireEvent.click(screen.getByRole("button", { name: "Silenciar vídeo" }));
    expect(player).toHaveProperty("muted", true);
    fireEvent.click(screen.getByRole("button", { name: "Reproduzir desde o início" }));
    expect(player.currentTime).toBe(0);
    expect(screen.getByRole("button", { name: "Pausar demonstração" })).toBeInTheDocument();
  });

  it("seleciona a versão HEVC transparente no Safari", async () => {
    vi.spyOn(navigator, "userAgent", "get").mockReturnValue("Mozilla/5.0 (Macintosh; Intel Mac OS X) AppleWebKit/605.1.15 Version/18.0 Safari/605.1.15");
    open("/");
    await screen.findByRole("heading", { level: 1 });
    expect(document.querySelector("#demo-screen video")).toHaveAttribute("src", "/marketing/hypou-film-alpha.mov");
    expect(screen.getByLabelText("Vídeo demonstrativo: cadastrar um desejo e receber uma notificação")).toHaveAttribute("src", "/marketing/desejos-demo-alpha.mov");
  });

  it("começa pela abertura na primeira reprodução e no primeiro capítulo", async () => {
    open("/");
    await screen.findByRole("heading", { level: 1 });
    const player = document.querySelector<HTMLVideoElement>("#demo-screen video")!;
    expect(player).toHaveAttribute("poster", "/marketing/hypou-film-inicio.webp");
    Object.defineProperty(player, "readyState", { configurable: true, value: 1 });
    fireEvent.click(screen.getByRole("button", { name: /negociar: deu certo/i }));
    fireEvent.click(screen.getByRole("button", { name: "Reproduzir demonstração" }));
    expect(player.currentTime).toBe(0);
    player.currentTime = 8.2;
    fireEvent.click(screen.getByRole("button", { name: "Pausar demonstração" }));
    fireEvent.click(screen.getByRole("button", { name: "Reproduzir demonstração" }));
    expect(player.currentTime).toBe(8.2);
    fireEvent.click(screen.getByRole("button", { name: /explorar: explore/i }));
    expect(player.currentTime).toBe(0);
  });

  it("retoma o tempo e o capítulo após pausar com movimento reduzido", async () => {
    vi.spyOn(window, "matchMedia").mockReturnValue({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() } as unknown as MediaQueryList);
    open("/");
    await screen.findByRole("heading", { level: 1 });
    const play = () => fireEvent.click(screen.getByRole("button", { name: "Reproduzir demonstração" }));
    const mountedPlayer = () => {
      const player = document.querySelector<HTMLVideoElement>("#demo-screen video")!;
      Object.defineProperty(player, "readyState", { configurable: true, value: 1 });
      fireEvent.loadedMetadata(player);
      return player;
    };
    play();
    let player = mountedPlayer();
    player.currentTime = 8.2;
    fireEvent.click(screen.getByRole("button", { name: "Pausar demonstração" }));
    expect(document.querySelector("#demo-screen video")).toBeNull();
    play();
    player = mountedPlayer();
    expect(player.currentTime).toBe(8.2);
    fireEvent.click(screen.getByRole("button", { name: /negociar: deu certo/i }));
    play();
    player = mountedPlayer();
    expect(player.currentTime).toBe(18);
    player.currentTime = 24;
    fireEvent.ended(player);
    play();
    expect(mountedPlayer().currentTime).toBe(0);
  });

  it("reverte o FAQ e mantém o menu fechado fora da navegação por teclado", async () => {
    open("/");
    await screen.findByRole("heading", { level: 1 });
    const question = screen.getByRole("button", { name: "O que é o HYPOU?" });
    for (const expanded of ["true", "false", "true"]) {
      fireEvent.click(question, { detail: 1 });
      expect(question).toHaveAttribute("aria-expanded", expanded);
      expect(document.getElementById(question.getAttribute("aria-controls")!)).toHaveAttribute("aria-hidden", expanded === "true" ? "false" : "true");
    }
    const menu = screen.getByRole("button", { name: "Abrir menu" });
    fireEvent.click(menu);
    expect(menu).toHaveAttribute("aria-expanded", "true");
    fireEvent.keyDown(menu, { key: "Escape" });
    expect(menu).toHaveFocus();
    expect(menu).toHaveAttribute("aria-expanded", "false");
    expect(document.getElementById("marketing-navigation")).toHaveAttribute("hidden");
  });


  it("inicia desejos sem som ao entrar na tela e preserva a pausa manual ao voltar", async () => {
    let notify!: IntersectionObserverCallback;
    vi.stubGlobal("IntersectionObserver", class {
      constructor(callback: IntersectionObserverCallback) { notify = callback; }
      observe() {} disconnect() {}
    });
    const play = vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue();
    render(<WishlistFeature />);
    const video = screen.getByLabelText("Vídeo demonstrativo: cadastrar um desejo e receber uma notificação");
    const show = (ratio: number) => act(() => notify([{ isIntersecting: ratio > 0, intersectionRatio: ratio } as IntersectionObserverEntry], {} as IntersectionObserver));
    show(.2);
    expect(play).not.toHaveBeenCalled();
    show(.6);
    await waitFor(() => expect(play).toHaveBeenCalledTimes(1));
    expect(video).toHaveAttribute("autoplay");
    expect(video).toHaveAttribute("loop");
    expect(video).toHaveProperty("muted", true);
    fireEvent.play(video);
    fireEvent.click(video);
    expect(video).not.toHaveAttribute("autoplay");
    show(0);
    show(.7);
    expect(play).toHaveBeenCalledTimes(1);
    expect(HTMLMediaElement.prototype.pause).toHaveBeenCalled();
  });

  it("aguarda um comando para desejos com movimento reduzido", async () => {
    let notify!: IntersectionObserverCallback;
    vi.stubGlobal("IntersectionObserver", class {
      constructor(callback: IntersectionObserverCallback) { notify = callback; }
      observe() {} disconnect() {}
    });
    const play = vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue();
    render(<MarketingMotionContext.Provider value={{ reducedMotion: true }}><WishlistFeature /></MarketingMotionContext.Provider>);
    act(() => notify([{ isIntersecting: true, intersectionRatio: 1 } as IntersectionObserverEntry], {} as IntersectionObserver));
    expect(play).not.toHaveBeenCalled();
    fireEvent.keyDown(screen.getByLabelText("Vídeo demonstrativo: cadastrar um desejo e receber uma notificação"), { key: "Enter" });
    await waitFor(() => expect(play).toHaveBeenCalled());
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
    expect(await screen.findByRole("heading", { name: "Excluir conta e dados do Hypou" }, { timeout: 12000 })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Solicitar por e-mail" })).toHaveAttribute("href", expect.stringContaining("mailto:hypouapp@gmail.com"));
    expect(screen.getByRole("navigation", { name: "Navegação principal" })).toBeInTheDocument();
    expect(screen.queryByTestId("native-shell")).not.toBeInTheDocument();
    expect(screen.queryByText(/exclusão solicitada/i)).not.toBeInTheDocument();
  });
});
