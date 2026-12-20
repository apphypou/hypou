import type { ReactNode } from "react";
import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { Capacitor } from "@capacitor/core";
import { expect, it, vi } from "vitest";
import ExcluirConta from "@/pages/ExcluirConta";
import Privacidade from "@/pages/Privacidade";
import { approximateCoordinates } from "@/lib/approximateLocation";

vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <div>{children}</div> }));
it("serves actionable deletion instructions after logout in the native app", async () => {
  render(<MemoryRouter initialEntries={["/excluir-conta"]}><ExcluirConta /></MemoryRouter>);
  expect(await screen.findByRole("heading", { name: "Excluir conta e dados do Hypou" })).toBeVisible();
  expect(screen.getByRole("link", { name: "Solicitar por e-mail" })).toHaveAttribute("href", expect.stringContaining("mailto:hypouapp@gmail.com"));
  expect(screen.getByText(/não depende de ter um iPhone/)).toBeVisible();
  expect(screen.queryByRole("navigation")).not.toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Voltar para o login" })).not.toBeInTheDocument();
});
it.each([true, false])("offers login after deletion confirmation only in the native app (%s)", (native) => {
  const platform = vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(native);
  try {
    render(<MemoryRouter initialEntries={["/excluir-conta?solicitada=1"]}><ExcluirConta /></MemoryRouter>);
    expect(screen.getByRole("status")).toHaveTextContent("sessão neste aparelho foi encerrada");
    const login = screen.queryByRole("link", { name: "Voltar para o login" });
    if (native) expect(login).toHaveAttribute("href", "/login");
    else expect(login).not.toBeInTheDocument();
  } finally {
    platform.mockRestore();
  }
});
it("explains AI data flow without supplier names or claiming full-video analysis", async () => {
  const { container } = render(<MemoryRouter initialEntries={["/privacidade"]}><Privacidade /></MemoryRouter>);
  await screen.findByRole("heading", { name: "Política de Privacidade" });
  expect(container.textContent).toContain("serviços de IA de terceiros");
  expect(container.textContent).toContain("O vídeo em si não é enviado");
  expect(container.textContent).not.toMatch(/OpenRouter|OpenAI|Tavily|Supabase|Luna/i);
  expect(screen.getByRole("link", { name: /Solicitar exclusão/ })).toHaveAttribute("href", "/excluir-conta");
});
it("minimizes coordinate precision before a new location is transmitted", () => {
  expect(approximateCoordinates(-23.556812, -46.632181)).toEqual({ lat: -23.6, lng: -46.6 });
});
