import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import OnboardingTour from "@/components/OnboardingTour";

const { getProfile, updateProfile } = vi.hoisted(() => ({
  getProfile: vi.fn(),
  updateProfile: vi.fn(),
}));

vi.mock("@/services/profileService", () => ({ getProfile, updateProfile }));

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe("OnboardingTour", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue();
    vi.spyOn(HTMLMediaElement.prototype, "pause").mockImplementation(() => {});
  });

  it("avança pelas três etapas e registra a confirmação no perfil", async () => {
    getProfile.mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: null });
    updateProfile.mockResolvedValue({});
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const { rerender } = render(
      <QueryClientProvider client={queryClient}><OnboardingTour userId="user-1" /></QueryClientProvider>,
    );

    expect(await screen.findByRole("heading", { name: /encontre sua próxima troca/i })).toBeInTheDocument();
    expect(screen.getByText("1 de 3")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Continuar" }));
    expect(await screen.findByRole("heading", { name: "Gostou? Dê like." })).toBeInTheDocument();
    expect(screen.getByText("2 de 3")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Continuar" }));
    expect(await screen.findByRole("heading", { name: /monte sua proposta/i })).toBeInTheDocument();
    expect(screen.getByText("3 de 3")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Começar a explorar" }));
    await waitFor(() => expect(updateProfile).toHaveBeenCalledWith("user-1", {
      product_tour_completed_at: expect.any(String),
    }));
    expect(screen.queryByRole("heading", { name: /encontre sua próxima troca/i })).not.toBeInTheDocument();

    getProfile.mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: "2026-08-28T00:00:00.000Z" });
    rerender(<QueryClientProvider client={queryClient}><OnboardingTour userId="user-2" /></QueryClientProvider>);
    await waitFor(() => expect(getProfile).toHaveBeenCalledWith("user-2"));
    expect(screen.queryByRole("heading", { name: /encontre sua próxima troca/i })).not.toBeInTheDocument();
  });

  it("continua encerrado ao voltar para Explorar antes de o perfil ser recarregado", async () => {
    getProfile.mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: null });
    updateProfile.mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: "2026-09-06T12:00:00.000Z" });
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const wrapper = ({ children }: { children: React.ReactNode }) => (
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );
    const firstRender = render(<OnboardingTour userId="user-1" />, { wrapper });

    expect(await screen.findByRole("heading", { name: /encontre sua próxima troca/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Pular" }));
    await waitFor(() => expect(updateProfile).toHaveBeenCalledTimes(1));
    firstRender.unmount();

    render(<OnboardingTour userId="user-1" />, { wrapper });
    expect(screen.queryByRole("heading", { name: /encontre sua próxima troca/i })).not.toBeInTheDocument();
    expect(queryClient.getQueryData(["product-tour", "user-1"])).toMatchObject({
      product_tour_completed_at: expect.any(String),
    });
    expect(localStorage.getItem("hypou:product-tour:user-1")).toBeTruthy();
  });

  it("permite voltar e mantém a ação principal disponível", async () => {
    getProfile.mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: null });
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });

    render(
      <QueryClientProvider client={queryClient}><OnboardingTour userId="user-1" /></QueryClientProvider>,
    );

    const continueButton = await screen.findByRole("button", { name: "Continuar" });
    expect(screen.queryByRole("button", { name: "Voltar" })).not.toBeInTheDocument();
    fireEvent.click(continueButton);
    fireEvent.click(screen.getByRole("button", { name: "Voltar" }));
    expect(screen.getByRole("heading", { name: "Encontre sua próxima troca" })).toBeInTheDocument();
  });

  it("abre com foco no tutorial e permite sair pelo teclado", async () => {
    getProfile.mockResolvedValue({ onboarding_completed: true, product_tour_completed_at: null });
    updateProfile.mockResolvedValue({});
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(<QueryClientProvider client={queryClient}><OnboardingTour userId="keyboard-user" /></QueryClientProvider>);

    const dialog = await screen.findByRole("dialog");
    await waitFor(() => expect(dialog).toHaveFocus());
    fireEvent.keyDown(dialog, { key: "Escape" });
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(updateProfile).toHaveBeenCalledWith("keyboard-user", { product_tour_completed_at: expect.any(String) });
  });
});
