import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const data = vi.hoisted(() => ({ favorites: vi.fn(), wishes: vi.fn() }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "viewer" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({ profile: { display_name: "Pessoa" }, items: [], stats: {}, refetchProfile: vi.fn(), refetchItems: vi.fn() }) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
vi.mock("@/services/favoriteService", () => ({ getFavorites: data.favorites }));
vi.mock("@/services/wishlistService", () => ({ getWishlistItems: data.wishes, createWishlistItem: vi.fn(), updateWishlistItem: vi.fn(), deleteWishlistItem: vi.fn() }));
vi.mock("@/integrations/supabase/client", async () => ({ supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient }));
beforeEach(() => vi.clearAllMocks());

it("loads both lists while the user is still on My Items, then opens them without a new network wait", async () => {
  let finishFavorites!: (value: unknown[]) => void;
  let finishWishes!: (value: unknown[]) => void;
  data.favorites.mockReturnValue(new Promise(resolve => { finishFavorites = resolve; }));
  data.wishes.mockReturnValue(new Promise(resolve => { finishWishes = resolve; }));
  const { queryClient } = renderWithProviders(<MeuPerfil />);
  await waitFor(() => {
    expect(data.favorites).toHaveBeenCalledWith("viewer");
    expect(data.wishes).toHaveBeenCalledWith("viewer");
  });
  await act(async () => {
    finishFavorites([{ id: "item", name: "Câmera salva", user_id: "owner", market_value: 1000, item_images: [] }]);
    finishWishes([{ id: "wish", name: "Meu desejo", is_active: true }]);
  });
  await waitFor(() => expect(queryClient.getQueryState(["wishlist-items", "viewer"])?.status).toBe("success"));
  fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
  expect(screen.getByText("Câmera salva")).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Meus desejos" }));
  expect(screen.getByText("Meu desejo")).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
  expect(screen.getByText("Câmera salva")).toBeInTheDocument();
  expect(data.favorites).toHaveBeenCalledTimes(1);
  expect(data.wishes).toHaveBeenCalledTimes(1);
});
