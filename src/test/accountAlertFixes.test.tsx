import { lazy, Suspense, type ReactNode } from "react";
import { act, fireEvent, render, renderHook, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

const state = vi.hoisted(() => ({
  invoke: vi.fn(),
  signOut: vi.fn(),
  toast: vi.fn(),
  toastUi: vi.fn(),
  handlers: new Map<string, (payload: unknown) => void>(),
  authHandlers: new Set<(_event: string, session: unknown) => void>(),
}));

vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => false } }));
vi.mock("@capacitor/app", () => ({ App: { addListener: vi.fn() } }));
vi.mock("sonner", () => ({ toast: state.toast }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: state.toastUi }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <div>{children}</div> }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/lib/devicePushToken", () => ({
  getRememberedDevicePushToken: () => null,
  forgetDevicePushToken: vi.fn(),
}));
vi.mock("@/integrations/supabase/client", () => {
  const channel: any = {
    on: (_event: string, filter: { table: string }, handler: (payload: unknown) => void) => {
      state.handlers.set(filter.table, handler);
      return channel;
    },
    subscribe: () => channel,
  };
  return { supabase: {
    supabaseUrl: "https://gfvqympaaglkplzbocbl.supabase.co",
    auth: {
      onAuthStateChange: (handler: (_event: string, session: unknown) => void) => {
        state.authHandlers.add(handler);
        return { data: { subscription: { unsubscribe: () => state.authHandlers.delete(handler) } } };
      },
      getSession: async () => ({ data: { session: { user: { id: "account-1" } } } }),
      signOut: state.signOut,
    },
    functions: { invoke: state.invoke },
    channel: () => channel,
    removeChannel: vi.fn(),
  } };
});

import { AuthProvider, useAuth } from "@/hooks/useAuth";
import { useGlobalRealtimeAlerts } from "@/hooks/useGlobalRealtimeAlerts";
import Configuracoes from "@/pages/Configuracoes";
import ProtectedRoute from "@/components/ProtectedRoute";

const wrapper = ({ children }: { children: ReactNode }) => (
  <MemoryRouter><AuthProvider>{children}</AuthProvider></MemoryRouter>
);
const storageKey = `sb-${new URL(import.meta.env.VITE_SUPABASE_URL).hostname.split(".")[0]}-auth-token`;

describe("account deletion and proposal alerts", () => {
  beforeEach(() => {
    state.invoke.mockReset();
    state.signOut.mockReset();
    state.toast.mockReset();
    state.toastUi.mockReset();
    state.handlers.clear();
    state.authHandlers.clear();
    localStorage.clear();
  });

  it("keeps the account session when server deletion fails", async () => {
    state.invoke.mockResolvedValue({ data: null, error: new Error("server unavailable") });
    const { result } = renderHook(() => useAuth(), { wrapper });
    await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
    await expect(act(() => result.current.deleteAccount())).rejects.toThrow("server unavailable");
    expect(result.current.user?.id).toBe("account-1");
    expect(result.current.accountDeletionRequested).toBe(false);
    expect(state.signOut).not.toHaveBeenCalled();
  });

  it("clears the local account after server success even with falha do logout", async () => {
    localStorage.setItem(storageKey, "old-session");
    localStorage.setItem(`${storageKey}-code-verifier`, "old-code");
    state.invoke.mockResolvedValue({ data: { success: true }, error: null });
    state.signOut.mockResolvedValue({ error: new Error("network unavailable") });
    const signedOut = vi.fn();
    window.addEventListener("hypou:signed-out", signedOut);
    const { result } = renderHook(() => useAuth(), { wrapper });
    await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
    await act(() => result.current.deleteAccount());
    expect(localStorage.getItem(storageKey)).toBeNull();
    expect(localStorage.getItem(`${storageKey}-code-verifier`)).toBeNull();
    expect(result.current.user).toBeNull();
    expect(result.current.accountDeletionRequested).toBe(true);
    expect(result.current.session).toBeNull();
    expect(signedOut).toHaveBeenCalledTimes(1);
    window.removeEventListener("hypou:signed-out", signedOut);
  });

  it("clears the account after a normal local logout", async () => {
    state.invoke.mockResolvedValue({ data: { success: true }, error: null });
    state.signOut.mockResolvedValue({ error: null });
    const { result } = renderHook(() => useAuth(), { wrapper });
    await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
    await act(() => result.current.deleteAccount());
    expect(state.signOut).toHaveBeenCalledWith({ scope: "local" });
    expect(result.current.user).toBeNull();
    act(() => state.authHandlers.forEach(handler => handler("SIGNED_IN", { user: { id: "account-2" } })));
    expect(result.current.accountDeletionRequested).toBe(false);
  });

  it("shows successful deletion and clears cached private data after local logout fails", async () => {
    state.invoke.mockResolvedValue({ data: { success: true }, error: null });
    state.signOut.mockResolvedValue({ error: new Error("network unavailable") });
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    queryClient.setQueryData(["private"], "secret");
    render(
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={["/configuracoes"]}>
          <AuthProvider>
            <Routes>
              <Route path="/configuracoes" element={<Configuracoes />} />
              <Route path="/excluir-conta" element={<div>Exclusão solicitada</div>} />
            </Routes>
          </AuthProvider>
        </MemoryRouter>
      </QueryClientProvider>,
    );
    await waitFor(() => expect(screen.getByRole("button", { name: "Excluir conta" })).toBeInTheDocument());
    fireEvent.click(screen.getByRole("button", { name: "Excluir conta" }));
    fireEvent.click(screen.getByRole("button", { name: "Excluir permanentemente" }));
    await waitFor(() => expect(screen.getByText("Exclusão solicitada")).toBeInTheDocument());
    expect(queryClient.getQueryData(["private"])).toBeUndefined();
    expect(state.toastUi).toHaveBeenCalledWith(expect.objectContaining({ title: expect.stringContaining("Exclusão solicitada") }));
    expect(state.toastUi).not.toHaveBeenCalledWith(expect.objectContaining({ title: "Erro ao excluir conta" }));
  });

  it("shows deletion confirmation when SIGNED_OUT arrives before local signOut resolves", async () => {
    const Confirmation = lazy(async () => {
      await new Promise(resolve => setTimeout(resolve, 100));
      return { default: () => <div>Exclusão solicitada</div> };
    });
    state.invoke.mockResolvedValue({ data: { success: true }, error: null });
    let finishSignOut!: () => void;
    state.signOut.mockImplementation(async () => {
      state.authHandlers.forEach(handler => handler("SIGNED_OUT", null));
      await new Promise<void>(resolve => { finishSignOut = resolve; });
      return { error: null };
    });
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(<QueryClientProvider client={queryClient}><MemoryRouter initialEntries={["/configuracoes"]}>
      <AuthProvider><Suspense fallback={<div>Carregando página</div>}><Routes>
        <Route path="/configuracoes" element={<ProtectedRoute requireOnboarding={false}><Configuracoes /></ProtectedRoute>} />
        <Route path="/login" element={<div>Login</div>} />
        <Route path="/excluir-conta" element={<Confirmation />} />
      </Routes></Suspense></AuthProvider>
    </MemoryRouter></QueryClientProvider>);
    await waitFor(() => expect(screen.getByRole("button", { name: "Excluir conta" })).toBeInTheDocument());
    fireEvent.click(screen.getByRole("button", { name: "Excluir conta" }));
    fireEvent.click(screen.getByRole("button", { name: "Excluir permanentemente" }));
    try {
      await waitFor(() => expect(screen.getByText("Exclusão solicitada")).toBeInTheDocument());
      expect(screen.queryByText("Login")).not.toBeInTheDocument();
    } finally {
      await act(async () => finishSignOut?.());
    }
  });

  it("uses the single server notification for a cash-only proposal", async () => {
    state.signOut.mockResolvedValue({ error: null });
    renderHook(() => useGlobalRealtimeAlerts(), { wrapper });
    await waitFor(() => expect(state.handlers.has("notifications")).toBe(true));
    expect(state.handlers.has("matches")).toBe(false);
    act(() => state.handlers.get("notifications")?.({ new: {
      type: "proposal", title: "Nova proposta!", body: "Você recebeu uma oferta em dinheiro.",
      data: { match_id: "match-1" }, created_at: new Date().toISOString(),
    } }));
    expect(state.toast).toHaveBeenCalledTimes(1);
    expect(state.toast).toHaveBeenCalledWith("Nova proposta!", expect.objectContaining({
      description: "Você recebeu uma oferta em dinheiro.",
    }));
  });
});
