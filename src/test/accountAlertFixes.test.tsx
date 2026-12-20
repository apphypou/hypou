import { lazy, Suspense, type ReactNode } from "react";
import { act, fireEvent, render, renderHook, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { AuthRetryableFetchError } from "@supabase/supabase-js";
import { beforeEach, describe, expect, it, vi } from "vitest";

const state = vi.hoisted(() => ({
  invoke: vi.fn(),
  signOut: vi.fn(),
  getSession: vi.fn(),
  isNativePlatform: vi.fn(() => false),
  addAppListener: vi.fn(),
  pushToken: vi.fn(),
  rpc: vi.fn(),
  toast: vi.fn(),
  toastUi: vi.fn(),
  handlers: new Map<string, (payload: unknown) => void>(),
  authHandlers: new Set<(_event: string, session: unknown) => void>(),
}));

vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: state.isNativePlatform, getPlatform: () => "android" } }));
vi.mock("@capacitor/app", () => ({ App: { addListener: state.addAppListener } }));
vi.mock("sonner", () => ({ toast: state.toast }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: state.toastUi }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <div>{children}</div> }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/lib/devicePushToken", () => ({
  getRememberedDevicePushToken: state.pushToken,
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
      getSession: state.getSession,
      signOut: state.signOut,
    },
    functions: { invoke: state.invoke },
    rpc: state.rpc,
    channel: () => channel,
    removeChannel: vi.fn(),
  } };
});

import { AuthProvider, useAuth } from "@/hooks/useAuth";
import { useGlobalRealtimeAlerts } from "@/hooks/useGlobalRealtimeAlerts";
import Configuracoes from "@/pages/Configuracoes";
import ProtectedRoute from "@/components/ProtectedRoute";
import { authStorage } from "@/lib/authStorage";

const wrapper = ({ children }: { children: ReactNode }) => (
  <MemoryRouter><AuthProvider>{children}</AuthProvider></MemoryRouter>
);
const storageKey = `sb-${new URL(import.meta.env.VITE_SUPABASE_URL).hostname.split(".")[0]}-auth-token`;

describe("account deletion and proposal alerts", () => {
  beforeEach(() => {
    state.invoke.mockReset();
    state.signOut.mockReset();
    state.getSession.mockReset();
    state.getSession.mockResolvedValue({
      data: { session: { user: { id: "account-1" }, access_token: "owner-access" } },
    });
    state.isNativePlatform.mockReturnValue(false);
    state.addAppListener.mockReset();
    state.addAppListener.mockResolvedValue({ remove: async () => {} });
    state.pushToken.mockReset();
    state.pushToken.mockReturnValue(null);
    state.rpc.mockReset();
    state.toast.mockReset();
    state.toastUi.mockReset();
    state.handlers.clear();
    state.authHandlers.clear();
    localStorage.clear();
  });

  it("does not restore a session read before logout when the read resolves afterward", async () => {
    const oldSession = { user: { id: "account-1" } };
    let finishRead!: (value: { data: { session: typeof oldSession } }) => void;
    const pendingRead = new Promise<{ data: { session: typeof oldSession } }>((resolve) => {
      finishRead = resolve;
    });
    state.getSession.mockReturnValueOnce(pendingRead);
    const { result } = renderHook(() => useAuth(), { wrapper });
    act(() => state.authHandlers.forEach(handler => handler("INITIAL_SESSION", oldSession)));
    expect(result.current.user?.id).toBe("account-1");
    act(() => state.authHandlers.forEach(handler => handler("SIGNED_OUT", null)));
    expect(result.current.user).toBeNull();

    await act(async () => {
      finishRead({ data: { session: oldSession } });
      await pendingRead;
    });

    expect(result.current.session).toBeNull();
    expect(result.current.user).toBeNull();
  });

  it("keeps the new account when a delayed foreground session read returns the old account", async () => {
    state.isNativePlatform.mockReturnValue(true);
    const { result } = renderHook(() => useAuth(), { wrapper });
    await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
    const resume = state.addAppListener.mock.calls.find(([event]) => event === "appStateChange")?.[1];
    expect(resume).toBeTypeOf("function");

    const staleSession = { data: { session: { user: { id: "account-1" } } } };
    let finishRead!: (value: typeof staleSession) => void;
    state.getSession.mockReturnValueOnce(new Promise<typeof staleSession>((resolve) => {
      finishRead = resolve;
    }));
    const reading = resume({ isActive: true });
    act(() => state.authHandlers.forEach(handler => handler("SIGNED_IN", { user: { id: "account-2" } })));
    await act(async () => {
      finishRead(staleSession);
      await reading;
    });
    expect(result.current.user?.id).toBe("account-2");
  });

  it("clears this Android session when remote logout cannot be reached", async () => {
    state.isNativePlatform.mockReturnValue(true);
    const clearToken = vi.spyOn(authStorage, "removeItem").mockResolvedValueOnce();
    state.signOut.mockResolvedValueOnce({ error: new AuthRetryableFetchError("Offline", 0) })
      .mockImplementationOnce(async () => {
        state.authHandlers.forEach(handler => handler("SIGNED_OUT", null));
        return { error: null };
      });
    try {
      const { result } = renderHook(() => useAuth(), { wrapper });
      await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
      await act(async () => expect(await result.current.signOut()).toBe("device"));
      expect(clearToken).toHaveBeenCalledWith(storageKey);
      expect(state.signOut).toHaveBeenLastCalledWith({ scope: "local" });
      expect(result.current.user).toBeNull();
    } finally {
      clearToken.mockRestore();
    }
  });

  it("preserves the session for retry when the device token cannot be unlinked", async () => {
    state.isNativePlatform.mockReturnValue(true);
    state.pushToken.mockReturnValue("test-device-token");
    state.rpc.mockReturnValue({ abortSignal: vi.fn().mockResolvedValue({ error: new Error("Offline") }) });
    const { result } = renderHook(() => useAuth(), { wrapper });
    await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
    await expect(result.current.signOut()).rejects.toThrow("Offline");
    expect(result.current.user?.id).toBe("account-1");
    expect(state.signOut).not.toHaveBeenCalled();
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
    expect(state.toastUi).not.toHaveBeenCalledWith(expect.objectContaining({ title: expect.stringContaining("Exclusão solicitada") }));
    expect(state.toastUi).not.toHaveBeenCalledWith(expect.objectContaining({ title: "Erro ao excluir conta" }));
  });

  it("bounds account deletion, prevents another submission and keeps the session on an unconfirmed request", async () => {
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    queryClient.setQueryData(["private"], "cached");
    render(<QueryClientProvider client={queryClient}><MemoryRouter initialEntries={["/configuracoes"]}>
      <AuthProvider><Routes>
        <Route path="/configuracoes" element={<Configuracoes />} />
        <Route path="/excluir-conta" element={<div>Exclusão solicitada</div>} />
      </Routes></AuthProvider>
    </MemoryRouter></QueryClientProvider>);
    const open = await screen.findByRole("button", { name: "Excluir conta" });
    const controller = new AbortController();
    const deadline = vi.spyOn(AbortSignal, "timeout").mockReturnValueOnce(controller.signal);
    state.invoke.mockImplementationOnce((_name, options) => new Promise(resolve => {
      options.signal?.addEventListener("abort", () => resolve({ data: null, error: new Error("Transport aborted") }), { once: true });
    }));
    try {
      fireEvent.click(open);
      fireEvent.click(screen.getByRole("button", { name: "Excluir permanentemente" }));
      await waitFor(() => expect(state.invoke).toHaveBeenCalledTimes(1));
      expect(deadline).toHaveBeenCalledWith(10_000);
      expect(state.invoke).toHaveBeenCalledExactlyOnceWith("delete-account", {
        body: {}, headers: { Authorization: "Bearer owner-access" }, signal: controller.signal,
      });
      const pending = screen.getByRole("button", { name: "Solicitando exclusão…" });
      expect(pending).toBeDisabled();
      fireEvent.click(pending);
      expect(state.invoke).toHaveBeenCalledTimes(1);

      await act(async () => controller.abort());
      expect(screen.getByRole("button", { name: "Excluir conta" })).toBeEnabled();
      expect(state.toastUi).toHaveBeenCalledWith(expect.objectContaining({
        description: "Não foi possível confirmar o pedido de exclusão. Tente novamente.",
      }));
      expect(state.signOut).not.toHaveBeenCalled();
      expect(screen.queryByText("Exclusão solicitada")).not.toBeInTheDocument();
      expect(queryClient.getQueryData(["private"])).toBe("cached");
    } finally {
      deadline.mockRestore();
    }
  });

  it("cancels deletion if the session switches before obtaining its authorization", async () => {
    const { result } = renderHook(useAuth, { wrapper });
    await waitFor(() => expect(result.current.user?.id).toBe("account-1"));
    const replacement = { data: { session: { user: { id: "account-2" }, access_token: "other-access" } } };
    let finishRead!: (value: typeof replacement) => void;
    state.getSession.mockImplementationOnce(() => new Promise(resolve => { finishRead = resolve; }));
    await act(async () => {
      const deletion = result.current.deleteAccount();
      state.authHandlers.forEach(handler => handler("SIGNED_IN", replacement.data.session));
      finishRead?.(replacement);
      expect(await deletion).toBe(false);
    });
    expect(state.invoke).not.toHaveBeenCalled();
    expect(state.signOut).not.toHaveBeenCalled();
    expect(result.current.user?.id).toBe("account-2");
  });

  it("keeps the new account and its cache when the previous deletion is confirmed", async () => {
    let confirmDeletion!: (result: { data: { success: boolean }; error: null }) => void;
    state.invoke.mockImplementation(() => new Promise(resolve => { confirmDeletion = resolve; }));
    state.signOut.mockResolvedValue({ error: null });
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const ShowAccount = () => <p>{useAuth().user?.id ?? "Sem conta"}</p>;
    render(<QueryClientProvider client={queryClient}><MemoryRouter initialEntries={["/configuracoes"]}>
      <AuthProvider><ShowAccount /><Routes>
        <Route path="/configuracoes" element={<Configuracoes />} />
        <Route path="/excluir-conta" element={<div>Exclusão solicitada</div>} />
      </Routes></AuthProvider>
    </MemoryRouter></QueryClientProvider>);

    fireEvent.click(await screen.findByRole("button", { name: "Excluir conta" }));
    fireEvent.click(screen.getByRole("button", { name: "Excluir permanentemente" }));
    await waitFor(() => expect(state.invoke).toHaveBeenCalledTimes(1));
    act(() => state.authHandlers.forEach(handler => handler("SIGNED_IN", { user: { id: "account-2" } })));
    queryClient.setQueryData(["account-2", "profile"], "second-account");
    await act(async () => confirmDeletion({ data: { success: true }, error: null }));

    expect(state.signOut).not.toHaveBeenCalled();
    expect(screen.getByText("account-2")).toBeInTheDocument();
    expect(screen.queryByText("Exclusão solicitada")).not.toBeInTheDocument();
    expect(queryClient.getQueryData(["account-2", "profile"])).toBe("second-account");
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
