import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const { createWish, getWishes, toast } = vi.hoisted(() => ({
  createWish: vi.fn(), getWishes: vi.fn(), toast: vi.fn(),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "user-1" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({ profile: { display_name: "Teste" }, items: [], stats: {}, refetchProfile: vi.fn(), refetchItems: vi.fn() }) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
vi.mock("@/services/wishlistService", () => ({ createWishlistItem: createWish, getWishlistItems: getWishes, updateWishlistItem: vi.fn(), deleteWishlistItem: vi.fn() }));
vi.mock("@/integrations/supabase/client", async () => ({ supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient }));

const openForm = async () => {
  renderWithProviders(<MeuPerfil />);
  fireEvent.click(screen.getByRole("button", { name: "Meus desejos" }));
  fireEvent.click(await screen.findByRole("button", { name: "Adicionar desejo" }));
  return within(screen.getByRole("dialog"));
};

describe("formulário de desejos", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    getWishes.mockResolvedValue([]);
    createWish.mockResolvedValue({ id: "wish-1" });
  });

  it("usa apenas produto e detalhes e fecha após salvar", async () => {
    const form = await openForm();
    expect(form.getAllByRole("textbox")).toHaveLength(2);
    fireEvent.change(form.getByLabelText("O que você procura?"), { target: { value: "iPhone 15" } });
    fireEvent.change(form.getByLabelText("Detalhes (opcional)"), { target: { value: "256 GB" } });
    fireEvent.click(form.getByRole("button", { name: "Adicionar desejo" }));
    await waitFor(() => expect(createWish).toHaveBeenCalledWith("user-1", { name: "iPhone 15", details: "256 GB" }, expect.any(AbortSignal)));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("preserva o texto e permite tentar novamente quando salvar falha", async () => {
    createWish.mockRejectedValueOnce(new Error("Falha de conexão"));
    const form = await openForm();
    const name = form.getByLabelText("O que você procura?");
    fireEvent.change(name, { target: { value: "iPhone 15" } });
    fireEvent.click(form.getByRole("button", { name: "Adicionar desejo" }));
    expect(await form.findByRole("alert")).toHaveTextContent("Não foi possível salvar");
    expect(name).toHaveValue("iPhone 15");
    const button = form.getByRole("button", { name: "Adicionar desejo" });
    expect(button).toBeEnabled();
    fireEvent.click(button);
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(createWish).toHaveBeenCalledTimes(2);
  });

  it("libera o formulário quando o servidor não responde", async () => {
    createWish.mockImplementationOnce((_user, _input, signal: AbortSignal) => new Promise((_, reject) => {
      signal.addEventListener("abort", () => reject(new Error("Timeout")), { once: true });
    }));
    const form = await openForm();
    fireEvent.change(form.getByLabelText("O que você procura?"), { target: { value: "iPhone 15" } });
    vi.useFakeTimers();
    try {
      fireEvent.click(form.getByRole("button", { name: "Adicionar desejo" }));
      expect(form.getByRole("button", { name: "Salvando..." })).toBeDisabled();
      await act(() => vi.advanceTimersByTimeAsync(15_000));
      expect(form.getByRole("alert")).toHaveTextContent("Seus dados foram mantidos");
      expect(form.getByRole("button", { name: "Adicionar desejo" })).toBeEnabled();
    } finally {
      vi.useRealTimers();
    }
  });
});
