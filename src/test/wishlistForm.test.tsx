import { WishlistRequestConflictError, WishlistUnavailableError } from "@/services/wishlistService";
import { createHash } from "node:crypto";
import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const { createWish, updateWish, getWishes, toast } = vi.hoisted(() => ({
  createWish: vi.fn(), updateWish: vi.fn(), getWishes: vi.fn(), toast: vi.fn(),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "user-1" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({ profile: { display_name: "Teste" }, items: [], stats: {}, refetchProfile: vi.fn(), refetchItems: vi.fn() }) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
vi.mock("@/services/wishlistService", async original => ({ ...await original<object>(), createWishlistItem: createWish, getWishlistItems: getWishes, updateWishlistItem: updateWish, deleteWishlistItem: vi.fn() }));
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
    localStorage.clear();
    vi.stubGlobal("crypto", {
      randomUUID: crypto.randomUUID.bind(crypto),
      subtle: { digest: async (_algorithm: string, bytes: Uint8Array) => createHash("sha256").update(bytes).digest() },
    });
    getWishes.mockResolvedValue([]);
    createWish.mockImplementation(async (_userId, input, _signal, id) => ({
      ...input,
      id,
      is_active: true,
      created_at: "2026-11-16T10:00:00+00:00",
      updated_at: "2026-11-16T10:00:00+00:00",
    }));
  });

  afterEach(() => vi.unstubAllGlobals());

  it("usa apenas produto e detalhes e fecha após salvar", async () => {
    const form = await openForm();
    expect(form.getAllByRole("textbox")).toHaveLength(2);
    fireEvent.change(form.getByLabelText("O que você procura?"), { target: { value: "iPhone 15" } });
    fireEvent.change(form.getByLabelText("Detalhes (opcional)"), { target: { value: "256 GB" } });
    fireEvent.click(form.getByRole("button", { name: "Adicionar desejo" }));
    await waitFor(() => expect(createWish).toHaveBeenCalledWith("user-1", { name: "iPhone 15", details: "256 GB" }, expect.any(AbortSignal), expect.any(String)));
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
    expect(createWish.mock.calls[0][3]).toEqual(expect.any(String));
    expect(createWish.mock.calls[1][3]).toBe(createWish.mock.calls[0][3]);
  });

  it("reutiliza a mesma tentativa depois de fechar e reabrir o formulário", async () => {
    createWish.mockRejectedValueOnce(new Error("Falha de conexão"));
    const first = await openForm();
    fireEvent.change(first.getByLabelText("O que você procura?"), { target: { value: "iPhone 15" } });
    fireEvent.click(first.getByRole("button", { name: "Adicionar desejo" }));
    await first.findByRole("alert");
    fireEvent.keyDown(screen.getByRole("dialog"), { key: "Escape" });
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    fireEvent.click(screen.getByRole("button", { name: "Adicionar desejo" }));
    const reopened = within(await screen.findByRole("dialog"));
    fireEvent.change(reopened.getByLabelText("O que você procura?"), { target: { value: "iPhone 15" } });
    fireEvent.click(reopened.getByRole("button", { name: "Adicionar desejo" }));
    await waitFor(() => expect(createWish).toHaveBeenCalledTimes(2));
    expect(createWish.mock.calls[1][3]).toBe(createWish.mock.calls[0][3]);
  });

  it("keeps the entered wish visible when the saved request has other contents", async () => {
    createWish.mockRejectedValueOnce(new WishlistRequestConflictError());
    const form = await openForm();
    const name = form.getByLabelText("O que você procura?");
    fireEvent.change(name, { target: { value: "Câmera original" } });
    fireEvent.click(form.getByRole("button", { name: "Adicionar desejo" }));
    expect(await form.findByRole("alert")).toHaveTextContent("já está cadastrado com outros dados");
    expect(name).toHaveValue("Câmera original");
    expect(toast).not.toHaveBeenCalledWith({ title: "Desejo adicionado" });
  });

  it("offers an explicit new wish after a stale edit and keeps the draft", async () => {
    getWishes.mockResolvedValueOnce([{ id: "wish-1", name: "Câmera original", is_active: true }])
      .mockRejectedValue(new Error("Lista indisponível"));
    updateWish.mockRejectedValueOnce(new WishlistUnavailableError());
    renderWithProviders(<MeuPerfil />);
    fireEvent.click(screen.getByRole("button", { name: "Meus desejos" }));
    fireEvent.click(await screen.findByRole("button", { name: "Editar" }));
    const form = within(screen.getByRole("dialog"));
    const name = form.getByLabelText("O que você procura?");
    fireEvent.change(name, { target: { value: "Câmera editada" } });
    fireEvent.click(form.getByRole("button", { name: "Salvar desejo" }));
    expect(await form.findByRole("alert")).toHaveTextContent("não está mais disponível");
    expect(name).toHaveValue("Câmera editada");
    expect(form.getByRole("button", { name: "Adicionar desejo" })).toBeEnabled();
    expect(createWish).not.toHaveBeenCalled();
    expect(screen.queryByText("Câmera original")).not.toBeInTheDocument();

    fireEvent.click(form.getByRole("button", { name: "Adicionar desejo" }));
    expect(await screen.findByRole("heading", { name: "Câmera editada" })).toBeVisible();
    expect(createWish).toHaveBeenCalledOnce();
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
      await act(async () => { await Promise.resolve(); });
      await act(() => vi.advanceTimersByTimeAsync(15_000));
      expect(form.getByRole("alert")).toHaveTextContent("Seus dados foram mantidos");
      expect(form.getByRole("button", { name: "Adicionar desejo" })).toBeEnabled();
    } finally {
      vi.useRealTimers();
    }
  });
});
