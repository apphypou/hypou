import type { ReactNode } from "react";
import { act, fireEvent, render, renderHook, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

const state = vi.hoisted(() => ({
  invoke: vi.fn(),
  rpc: vi.fn(),
  rememberedPushToken: vi.fn(),
  forgetPushToken: vi.fn(),
  signOut: vi.fn(),
  toast: vi.fn(),
  toastUi: vi.fn(),
  handlers: new Map<string, (payload: unknown) => void>(),
}));

vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => false } }));
vi.mock("@capacitor/app", () => ({ App: { addListener: vi.fn() } }));
vi.mock("sonner", () => ({ toast: state.toast }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: state.toastUi }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <div>{children}</div> }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/lib/devicePushToken", () => ({
  getRememberedDevicePushToken: state.rememberedPushToken,
  forgetDevicePushToken: state.forgetPushToken,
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
    rpc: state.rpc,
    supabaseUrl: "https://gfvqympaaglkplzbocbl.supabase.co",
    auth: {
      onAuthStateChange: () => ({ data: { subscription: { unsubscribe: vi.fn() } } }),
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

const wrapper = ({ children }: { children: ReactNode }) => (
  <MemoryRouter><AuthProvider>{children}</AuthProvider></MemoryRouter>
);
const storageKey = `sb-${new URL(import.meta.env.VITE_SUPABASE_URL).hostname.split(".")[0]}-auth-token`;

beforeEach(()=>{
  state.signOut.mockReset();
  state.toastUi.mockReset();
  state.rpc.mockReset();
  state.rememberedPushToken.mockReset().mockReturnValue(null);
  state.forgetPushToken.mockReset();
  state.handlers.clear();
});
it("shows a recoverable error when logout fails instead of an unhandled rejection",async()=>{
 state.signOut.mockResolvedValueOnce({error:new Error("QA logout unavailable")}).mockResolvedValue({error:null});
 const client=new QueryClient();
 render(<QueryClientProvider client={client}><MemoryRouter initialEntries={["/configuracoes"]}><AuthProvider><Routes><Route path="/configuracoes" element={<Configuracoes/>}/><Route path="/" element={<p>Left settings</p>}/></Routes></AuthProvider></MemoryRouter></QueryClientProvider>);
 fireEvent.click(screen.getByRole("button",{name:"Sair da conta"}));
 await waitFor(()=>expect(state.toastUi).toHaveBeenCalledWith(expect.objectContaining({title:"Não foi possível sair da conta",variant:"destructive"})));
 expect(screen.queryByText("Left settings")).not.toBeInTheDocument();expect(screen.getByRole("button",{name:"Sair da conta"})).toBeEnabled();
 fireEvent.click(screen.getByRole("button",{name:"Sair da conta"}));await screen.findByText("Left settings");
});

it("bounds the push unlink request and allows logout only after a confirmed retry", async () => {
  const controller = new AbortController();
  const timeout = vi.spyOn(AbortSignal, "timeout").mockReturnValueOnce(controller.signal);
  const unlinkError = new Error("Push unlink timed out");
  const abortSignal = vi.fn((signal: AbortSignal) => new Promise(resolve => {
    signal.addEventListener("abort", () => resolve({ error: unlinkError }), { once: true });
  }));
  const retry = vi.fn().mockResolvedValue({ error: null });
  state.rememberedPushToken.mockReturnValue("qa-notification-token");
  state.rpc.mockReturnValueOnce({ abortSignal }).mockReturnValueOnce({ abortSignal: retry });
  state.signOut.mockResolvedValue({ error: null });
  const { result } = renderHook(useAuth, { wrapper });
  try {
    await waitFor(() => expect(result.current.loading).toBe(false));
    const attempt = result.current.signOut().catch(error => error);
    expect(timeout).toHaveBeenCalledWith(5000);
    expect(abortSignal).toHaveBeenCalledWith(controller.signal);
    controller.abort();
    expect(await attempt).toBe(unlinkError);
    expect(state.forgetPushToken).not.toHaveBeenCalled();
    expect(state.signOut).not.toHaveBeenCalled();
    await expect(result.current.signOut()).resolves.toBe("global");
    expect(state.rpc.mock.calls).toEqual(Array(2).fill([
      "unregister_device_token", { p_token: "qa-notification-token" },
    ]));
    expect(state.forgetPushToken).toHaveBeenCalledOnce();
    expect(state.signOut).toHaveBeenCalledOnce();
  } finally {
    timeout.mockRestore();
  }
});
