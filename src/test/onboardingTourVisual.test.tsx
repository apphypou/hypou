import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import OnboardingTour from "@/components/OnboardingTour";

vi.mock("@/services/profileService", () => ({
  getProfile: vi.fn().mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: null }),
  updateProfile: vi.fn().mockResolvedValue({}),
}));

beforeEach(() => {
  localStorage.clear();
  vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue();
  vi.spyOn(HTMLMediaElement.prototype, "pause").mockImplementation(() => {});
});
afterEach(() => { cleanup(); vi.restoreAllMocks(); });

it("ensina as três ações com capturas reais, progresso e chat somente após o aceite", async () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><OnboardingTour userId="visual-test" /></QueryClientProvider>);

  const explore = await screen.findByRole("img", { name: /tela explorar/i });
  expect(explore).toHaveAttribute("src", "/onboarding/explore-actions.webp");
  expect(screen.getByRole("img", { name: /iphone do anúncio, inteiro/i })).toBeVisible();
  expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "1");
  expect(explore).toHaveAttribute("height", "360");
  fireEvent.click(screen.getByRole("button", { name: "Continuar" }));
  expect(screen.getByLabelText(/Demonstração gravada no HYPOU/)).toHaveAttribute("src", "/onboarding/gestures.mp4");
  expect(screen.getByRole("dialog")).toHaveAccessibleDescription(/direita.*esquerda/i);
  expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "2");
  fireEvent.click(screen.getByRole("button", { name: "Continuar" }));
  expect(screen.getByRole("img", { name: /tela de proposta/i })).toHaveAttribute("src", "/onboarding/proposal.webp");
  expect(screen.getByRole("img", { name: /tela de proposta/i })).toHaveAttribute("height", "336");
  expect(screen.getByRole("dialog")).toHaveAccessibleDescription(/após o aceite/i);
  expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "3");
  expect(screen.getByRole("button", { name: "Pular" })).toBeEnabled();
  expect(screen.getByRole("button", { name: "Começar a explorar" })).toBeEnabled();
});
