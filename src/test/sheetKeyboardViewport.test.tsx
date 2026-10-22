import { act, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { Sheet, SheetContent, SheetDescription, SheetTitle } from "@/components/ui/sheet";

afterEach(() => vi.unstubAllGlobals());

it("keeps a bottom form above an overlay keyboard without adding a second inset when native resize works", () => {
  const viewport = Object.assign(new EventTarget(), { height: 900, offsetTop: 0 });
  vi.stubGlobal("visualViewport", viewport);
  vi.stubGlobal("innerHeight", 900);
  render(<Sheet open><SheetContent side="bottom">
    <SheetTitle>Novo desejo</SheetTitle><SheetDescription>Cadastre seu desejo</SheetDescription>
    <input aria-label="O que você procura?" /><button>Adicionar desejo</button>
  </SheetContent></Sheet>);
  const dialog = screen.getByRole("dialog");
  act(() => { viewport.height = 540; viewport.dispatchEvent(new Event("resize")); });
  expect(dialog.style.bottom).toBe("360px");
  expect(dialog.style.maxHeight).toBe("calc(540px - var(--safe-area-top))");
  act(() => { vi.stubGlobal("innerHeight", 540); window.dispatchEvent(new Event("resize")); });
  expect(dialog.style.bottom).toBe("0px");
  act(() => {
    vi.stubGlobal("innerHeight", 900); viewport.height = 900;
    viewport.dispatchEvent(new Event("resize"));
  });
  expect(dialog.style.bottom).toBe("0px");
  expect(dialog.style.maxHeight).toBe("");
});
