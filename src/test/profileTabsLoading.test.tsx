import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const data = vi.hoisted(() => ({ favorites: vi.fn(), wishes: vi.fn(), updateWish: vi.fn(), deleteWish: vi.fn() }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "viewer" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({ profile: { display_name: "Pessoa" }, items: [], stats: {}, refetchProfile: vi.fn(), refetchItems: vi.fn() }) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
vi.mock("@/services/favoriteService", () => ({ getFavorites: data.favorites }));
vi.mock("@/services/wishlistService", () => ({ getWishlistItems: data.wishes, createWishlistItem: vi.fn(), updateWishlistItem: data.updateWish, deleteWishlistItem: data.deleteWish }));
vi.mock("@/integrations/supabase/client", async () => ({ supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient }));
beforeEach(() => vi.clearAllMocks());

it("loads both lists while the user is still on My Items, then opens them without a new network wait", async () => {
  let finishFavorites!: (value: unknown[]) => void;
  let finishWishes!: (value: unknown[]) => void;
  data.favorites.mockReturnValue(new Promise(resolve => { finishFavorites = resolve; }));
  data.wishes.mockReturnValue(new Promise(resolve => { finishWishes = resolve; }));
  const { queryClient } = renderWithProviders(<MeuPerfil />);
  await waitFor(() => {
    expect(data.favorites).toHaveBeenCalledWith("viewer", expect.any(AbortSignal));
    expect(data.wishes).toHaveBeenCalledWith("viewer", expect.any(AbortSignal));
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

it("keeps loaded wishes visible when refreshing fails and offers a retry", async () => {
  data.favorites.mockResolvedValue([]);
  data.wishes.mockReset()
    .mockResolvedValueOnce([{ id: "wish", name: "Câmera desejada", is_active: true }])
    .mockRejectedValueOnce(new Error("offline"))
    .mockResolvedValueOnce([{ id: "wish", name: "Câmera atualizada", is_active: false }]);
  const { queryClient } = renderWithProviders(<MeuPerfil />);
  fireEvent.click(screen.getByRole("button", { name: "Meus desejos" }));
  expect(await screen.findByText("Câmera desejada")).toBeInTheDocument();

  await act(async () => {
    await queryClient.invalidateQueries({ queryKey: ["wishlist-items", "viewer"] });
  });
  expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível atualizar seus desejos.");
  expect(screen.getByText("Câmera desejada")).toBeInTheDocument();

  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(await screen.findByText("Câmera atualizada")).toBeInTheDocument();
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
});

it("serializes changes to one wish while keeping the other wishes actionable", async () => {
  const wishes = [
    { id: "wish-1", name: "Câmera desejada", is_active: true, updated_at: "2026-11-16T09:00:00+00:00" },
    { id: "wish-2", name: "Bicicleta desejada", is_active: true, updated_at: "2026-11-16T09:00:00+00:00" },
  ];
  data.favorites.mockResolvedValue([]);
  data.wishes.mockImplementation(async () => wishes);
  let finish!: () => void;
  const paused = { ...wishes[0], is_active: false, updated_at: "2026-11-16T09:01:00+00:00" };
  data.updateWish.mockImplementationOnce(() => new Promise<typeof paused>(resolve => {
    finish = () => resolve(paused);
  }));
  renderWithProviders(<MeuPerfil />);
  fireEvent.click(screen.getByRole("button", { name: "Meus desejos" }));
  const camera = within((await screen.findByText("Câmera desejada")).closest(".app-surface") as HTMLElement);
  const bike = within(screen.getByText("Bicicleta desejada").closest(".app-surface") as HTMLElement);
  fireEvent.click(camera.getByRole("button", { name: "Pausar aviso" }));
  fireEvent.click(camera.getByRole("button", { name: "Pausar aviso" }));
  fireEvent.click(camera.getByRole("button", { name: "Excluir desejo" }));
  expect(data.updateWish).toHaveBeenCalledTimes(1);
  expect(data.deleteWish).not.toHaveBeenCalled();
  expect(camera.getByRole("button", { name: "Editar" })).toBeDisabled();
  expect(bike.getByRole("button", { name: "Editar" })).toBeEnabled();
  data.wishes.mockRejectedValueOnce(new Error("offline"));
  await act(async () => finish());
  expect(await camera.findByRole("button", { name: "Ativar aviso" })).toBeEnabled();
  data.deleteWish.mockResolvedValueOnce(undefined);
  fireEvent.click(camera.getByRole("button", { name: "Excluir desejo" }));
  expect(data.deleteWish).toHaveBeenCalledWith("viewer", "wish-1", paused.updated_at);
});

it("refreshes availability only while Saved Items is open", async () => {
  vi.useFakeTimers();
  const item = { id: "item", name: "Câmera salva", market_value: 1000, item_images: [] };
  data.favorites.mockReset().mockResolvedValueOnce([item]).mockResolvedValueOnce([]).mockResolvedValue([item]);
  data.wishes.mockReset().mockResolvedValue([]);
  const view = renderWithProviders(<MeuPerfil />);
  const advance = async (ms: number) => {
    await act(async () => { await vi.advanceTimersByTimeAsync(ms); });
  };
  try {
    await advance(16_000);
    expect(data.favorites).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole("button", { name: "Itens Salvos" }));
    expect(screen.getByText("Câmera salva")).toBeInTheDocument();

    await advance(15_100);
    expect(screen.queryByText("Câmera salva")).not.toBeInTheDocument();
    await advance(15_100);
    expect(screen.getByText("Câmera salva")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Meus Itens" }));
    await advance(16_000);
    expect(data.favorites).toHaveBeenCalledTimes(3);
  } finally {
    view.unmount();
    vi.useRealTimers();
  }
});
