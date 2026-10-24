import { fireEvent, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const state = vi.hoisted(() => ({
  profile: { display_name: "Carla QA" } as { display_name: string } | undefined,
  items: [] as Array<Record<string, unknown>>,
  isProfileError: false, isItemsError: false,
  refetchProfile: vi.fn(), refetchItems: vi.fn(), getFavorites: vi.fn(),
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
  state.isProfileError = false; state.isItemsError = false;
  state.getFavorites.mockReset().mockResolvedValue([]);
});

describe("profile read failures", () => {
  it("distinguishes failed saved-item reads from an empty list and recovers on retry", async () => {
    state.getFavorites.mockRejectedValueOnce(new Error("QA503")).mockResolvedValueOnce([
      { id: "saved-qa", name: "Item salvo QA", market_value: 50, item_images: [] },
    ]);
    renderWithProviders(<MeuPerfil />);
    fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível carregar seus itens salvos.");
    expect(screen.queryByText("Nenhum item salvo")).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(await screen.findByText("Item salvo QA")).toBeInTheDocument();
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
