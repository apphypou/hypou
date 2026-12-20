import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const state = vi.hoisted(() => ({
  profile: { display_name: "Carla QA" } as { display_name: string } | undefined,
  items: [] as Array<Record<string, unknown>>,
  isProfileError: false, isItemsError: false, isStatsError: false,
  refetchProfile: vi.fn(), refetchItems: vi.fn(), refetchStats: vi.fn(), getFavorites: vi.fn(),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "qa-user" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({ ...state, stats: {}, isLoading: false, isItemsLoading: false }) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: vi.fn() }) }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
vi.mock("@/services/favoriteService", () => ({ getFavorites: state.getFavorites }));
vi.mock("@/services/wishlistService", () => ({ getWishlistItems: async () => [] }));
vi.mock("@/integrations/supabase/client", async () => ({ supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient }));

beforeEach(() => {
  vi.clearAllMocks();
  state.profile = { display_name: "Carla QA" }; state.items = [];
  state.isProfileError = false; state.isItemsError = false; state.isStatsError = false;
  state.getFavorites.mockReset().mockResolvedValue([]);
});

describe("profile read failures", () => {
  it("shows the statistics retry after the profile actions and lets wishes open", async () => {
    state.isStatsError = true;
    renderWithProviders(<MeuPerfil />);
    const alert = screen.getByRole("alert");
    const wishes = screen.getByRole("button", { name: "Meus desejos" });
    expect(wishes.compareDocumentPosition(alert) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(alert).toHaveTextContent("Não foi possível atualizar as estatísticas.");

    fireEvent.click(wishes);
    expect(await screen.findByRole("button", { name: "Adicionar desejo" })).toBeVisible();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(state.refetchStats).toHaveBeenCalledOnce();
  });

  it("restores the saved tab from the profile route", async () => {
    state.getFavorites.mockResolvedValueOnce([
      { id: "saved-qa", name: "Item salvo QA", market_value: 50, item_images: [] },
    ]);
    renderWithProviders(<MeuPerfil />, { route: "/meu-perfil?aba=salvos" });
    expect(await screen.findByRole("link", { name: "Abrir anúncio Item salvo QA" })).toBeVisible();
  });

  it("distinguishes failed saved-item reads from an empty list and recovers on retry", async () => {
    state.getFavorites.mockRejectedValueOnce(new Error("QA503")).mockResolvedValueOnce([
      { id: "saved-qa", name: "Item salvo QA", market_value: 50, item_images: [] },
    ]);
    renderWithProviders(<MeuPerfil />);
    fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar seus itens salvos.");
    expect(screen.queryByText("Nenhum item salvo")).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(await screen.findByRole("link", { name: "Abrir anúncio Item salvo QA" })).toHaveAttribute("href", "/explorar?item=saved-qa");
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    expect(state.getFavorites).toHaveBeenCalledTimes(2);
  });

  it("does not present failed own-item reads as a first-time user", () => {
    state.isItemsError = true;
    renderWithProviders(<MeuPerfil />);
    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar seus itens.");
    expect(screen.queryByText("Seu primeiro item muda tudo")).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(state.refetchItems).toHaveBeenCalledOnce();
  });

  it("does not invent an unnamed profile after a failed profile read", () => {
    state.profile = undefined; state.isProfileError = true;
    renderWithProviders(<MeuPerfil />);
    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar seu perfil.");
    expect(screen.queryByText("Sem nome")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Editar Perfil/ })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(state.refetchProfile).toHaveBeenCalledOnce();
  });

  it("keeps saved items visible when a refresh fails and clears the warning after retry", async () => {
    state.getFavorites.mockResolvedValueOnce([
      { id: "saved-qa", name: "Item salvo QA", market_value: 50, item_images: [] },
    ]).mockRejectedValueOnce(new Error("QA503")).mockResolvedValueOnce([]);
    const { queryClient } = renderWithProviders(<MeuPerfil />);
    fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
    expect(await screen.findByText("Item salvo QA")).toBeInTheDocument();

    await act(async () => {
      await queryClient.invalidateQueries({ queryKey: ["my-favorites", "qa-user"] });
    });
    expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível atualizar seus itens salvos.");
    expect(screen.getByText("Item salvo QA")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(await screen.findByText("Nenhum item salvo")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("keeps the real empty state after a successful empty response", async () => {
    renderWithProviders(<MeuPerfil />);
    expect(screen.getByText("Seu primeiro item muda tudo")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
    expect(await screen.findByText("Nenhum item salvo")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("retains cached profile and own items if a background refresh fails", async () => {
    state.isProfileError = true; state.isItemsError = true;
    state.items = [{ id: "cached-qa", name: "Item em cache QA", market_value: 50, item_images: [] }];
    renderWithProviders(<MeuPerfil />);
    await waitFor(() => expect(screen.getByText("Item em cache QA")).toBeInTheDocument());
    expect(screen.getByText("Carla QA")).toBeInTheDocument();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});
