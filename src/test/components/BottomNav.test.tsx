import { describe, it, expect, vi } from "vitest";
import { screen } from "@testing-library/react";
import BottomNav from "@/components/BottomNav";
import { renderWithProviders } from "@/test/helpers/renderWithProviders";

vi.mock("@/hooks/useUnreadCount", () => ({
  useUnreadCount: () => 0,
}));

vi.mock("@/hooks/useAuth", () => ({
  useAuth: () => ({ user: { id: "user-1" }, loading: false }),
}));

describe("BottomNav", () => {
  it("01 renderiza 4 tabs", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    expect(container.querySelectorAll("a").length).toBe(4);
  });

  it("02 nav é fixed e flutuante", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    expect((container.firstChild as HTMLElement).className).toMatch(/fixed/);
  });

  it("03 renderiza nav element", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    expect(container.querySelector("nav")).toBeTruthy();
  });

  it("04 nav tem backdrop-blur (Liquid Glass)", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    const nav = container.querySelector("nav")!;
    expect(nav.className).toMatch(/backdrop-blur/);
  });

  it("05 links têm altura mínima de tap target", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    const links = container.querySelectorAll("a");
    links.forEach((link) => {
      const heightClass = Array.from(link.classList).find((className) => /^min-h-\d+$/.test(className));
      const height = Number(heightClass?.replace("min-h-", ""));
      expect(height).toBeGreaterThanOrEqual(12);
    });
  });

  it("06 permite que a aba cresça quando o texto precisa quebrar", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    const links = container.querySelectorAll("a");
    links.forEach((link) => {
      expect(link).toHaveClass("min-h-12");
      expect(Array.from(link.classList).some((className) => /^h-\d+$/.test(className))).toBe(false);
    });
  });

  it("07 limita a largura e reduz o espaçamento do container", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    const wrapper = container.firstChild as HTMLElement;
    const nav = container.querySelector("nav")!;

    expect(wrapper).toHaveClass("left-4", "right-4");
    expect(nav).toHaveClass("max-w-[22rem]", "px-2", "py-1.5");
  });

  it("08 usa wrapper que pode ser ocultado por overlays bloqueantes", () => {
    const { container } = renderWithProviders(<BottomNav activeTab="explorar" />);
    expect(container.firstChild).toHaveClass("hypou-bottom-nav-wrapper");
  });
});

describe("BottomNav unread", () => {
  it("09 mostra badge numérico quando há mensagens não lidas", async () => {
    vi.resetModules();
    vi.doMock("@/hooks/useUnreadCount", () => ({ useUnreadCount: () => 5 }));
    const { default: BN } = await import("@/components/BottomNav");
    renderWithProviders(<BN activeTab="explorar" />);
    expect(screen.getByLabelText(/5 novas mensagens/i)).toHaveTextContent("5");
  });

  it("10 limita badge a 99+ quando >99", async () => {
    vi.resetModules();
    vi.doMock("@/hooks/useUnreadCount", () => ({ useUnreadCount: () => 150 }));
    const { default: BN } = await import("@/components/BottomNav");
    renderWithProviders(<BN activeTab="explorar" />);
    expect(screen.getByLabelText(/150 novas mensagens/i)).toHaveTextContent("99+");
  });

  it("11 oculta badge quando contagem é 0", async () => {
    vi.resetModules();
    vi.doMock("@/hooks/useUnreadCount", () => ({ useUnreadCount: () => 0 }));
    const { default: BN } = await import("@/components/BottomNav");
    const { container } = renderWithProviders(<BN activeTab="explorar" />);
    expect(container.querySelector("[aria-label*='novas mensagens']")).toBeNull();
  });
});
