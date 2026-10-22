import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { readFileSync } from "node:fs";
import { afterEach, describe, expect, it, vi } from "vitest";
import { Capacitor } from "@capacitor/core";
import BottomNav from "@/components/BottomNav";
import { renderToStaticMarkup } from "react-dom/server";
import { MemoryRouter } from "react-router-dom";

vi.mock("@/hooks/useUnreadCount", () => ({ useUnreadCount: () => 0 }));
vi.mock("@/hooks/useTradeBadgeCount", () => ({ useTradeBadgeCount: () => 0 }));

afterEach(() => vi.restoreAllMocks());

describe("BottomNav system navigation clearance", () => {
  it.each(["android", "ios", "web"])("keeps the expected safe-area offset on %s", (platform) => {
    vi.spyOn(Capacitor, "getPlatform").mockReturnValue(platform);
    vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(platform !== "web");
    // Server rendering preserves CSS variables that JSDOM's CSS parser drops.
    const html = renderToStaticMarkup(<QueryClientProvider client={new QueryClient()}><MemoryRouter><BottomNav activeTab="perfil" /></MemoryRouter></QueryClientProvider>);
    const offset = platform === "ios" ? "-0.5rem" : platform === "android" ? "0rem" : "0.75rem";
    expect(html.includes(`bottom:calc(${offset} + var(--safe-area-bottom))`)).toBe(true);
  });

  it("prefers Capacitor system insets, including zero when native padding already reserves the bars", () => {
    const css = readFileSync("src/index.css", "utf8");
    for (const side of ["top", "right", "bottom", "left"]) {
      expect(css.includes(`--safe-area-${side}: var(--safe-area-inset-${side}, env(safe-area-inset-${side}, 0px));`)).toBe(true);
    }
  });
});
