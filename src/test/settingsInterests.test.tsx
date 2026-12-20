import { act, cleanup, fireEvent, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import Configuracoes from "@/pages/Configuracoes";

const state = vi.hoisted(() => ({
  user: { id: "settings-user" }, load: vi.fn(), save: vi.fn(), toast: vi.fn(),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: state.user, signOut: vi.fn(), deleteAccount: vi.fn() }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: state.toast }) }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: React.ReactNode }) => children }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  from: (table: string) => {
    if (table !== "user_categories") throw new Error(`Unexpected table ${table}`);
    return { select: () => ({ eq: () => ({ abortSignal: () => state.load() }) }) };
  },
  rpc: (...args: unknown[]) => ({ abortSignal: () => state.save(...args) }),
} }));

const open = () => fireEvent.click(screen.getByRole("button", { name: "Interesses" }));
const save = () => screen.getByRole("button", { name: "Salvar Preferências" });
describe("settings interests data safety", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    state.load.mockResolvedValue({ data: [{ category: "Celulares" }], error: null });
    state.save.mockResolvedValue({ data: null, error: null });
  });
  afterEach(cleanup);

  it("blocks saving while loading and persists loaded preferences", async () => {
    let resolve!: (r: unknown) => void;
    state.load.mockReturnValueOnce(new Promise(r => { resolve = r; }));
    renderWithProviders(<Configuracoes />); open();
    expect(save()).toBeDisabled();
    await act(async () => resolve({ data: [{ category: "Celulares" }], error: null }));
    await waitFor(() => expect(save()).toBeEnabled());
    fireEvent.click(save());
    await waitFor(() => expect(state.save).toHaveBeenCalledWith("replace_user_categories", {
      p_user_id: "settings-user", p_categories: ["Celulares"],
    }));
  });

  it("does not turn a failed load into an empty saved preference; retry recovers", async () => {
    state.load.mockResolvedValueOnce({ data: null, error: new Error("Network unavailable") });
    renderWithProviders(<Configuracoes />); open();
    await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar seus interesses"));
    expect(save()).toBeDisabled();
    fireEvent.click(save()); expect(state.save).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    await waitFor(() => expect(save()).toBeEnabled());
    fireEvent.click(save());
    await waitFor(() => expect(state.save).toHaveBeenCalledWith("replace_user_categories", {
      p_user_id: "settings-user", p_categories: ["Celulares"],
    }));
  });

  it("keeps the selection and permits retry after a failed save", async () => {
    state.save.mockResolvedValueOnce({ status: 503, data: null, error: new Error("Write unavailable") });
    renderWithProviders(<Configuracoes />); open();
    await waitFor(() => expect(state.load).toHaveBeenCalled());
    await waitFor(() => expect(save()).toBeEnabled());
    fireEvent.click(screen.getByRole("button", { name: /Instrumentos/ }));
    fireEvent.click(save());
    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Erro ao salvar categorias" })));
    expect(save()).toBeEnabled(); fireEvent.click(save());
    await waitFor(() => expect(state.save).toHaveBeenCalledTimes(2));
    expect(state.save.mock.calls[1][1].p_categories).toEqual(["Celulares", "Instrumentos"]);
  });

  it("confirms a lost save response only when all selected interests were stored", async () => {
    state.save.mockResolvedValueOnce({ status: 503, error: new Error("Response unavailable") });
    renderWithProviders(<Configuracoes />); open();
    await waitFor(() => expect(save()).toBeEnabled());
    fireEvent.click(screen.getByRole("button", { name: /Instrumentos/ }));
    state.load.mockResolvedValueOnce({ data: [{ category: "Instrumentos" }, { category: "Celulares" }], error: null });
    fireEvent.click(save());

    await waitFor(() => expect(state.toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Categorias atualizadas! ✨" })));
    expect(state.save).toHaveBeenCalledTimes(1);
    expect(state.load).toHaveBeenCalledTimes(2);
  });
});
