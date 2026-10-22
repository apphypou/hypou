import type { ReactNode } from "react";
import { act, fireEvent, render, renderHook, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

const state = vi.hoisted(() => ({
  invoke: vi.fn(),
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

beforeEach(()=>{state.signOut.mockReset();state.toastUi.mockReset();state.handlers.clear();});
it("shows a recoverable error when logout fails instead of an unhandled rejection",async()=>{
 state.signOut.mockResolvedValueOnce({error:new Error("QA logout unavailable")}).mockResolvedValue({error:null});
 const client=new QueryClient();
 render(<QueryClientProvider client={client}><MemoryRouter initialEntries={["/configuracoes"]}><AuthProvider><Routes><Route path="/configuracoes" element={<Configuracoes/>}/><Route path="/" element={<p>Left settings</p>}/></Routes></AuthProvider></MemoryRouter></QueryClientProvider>);
 fireEvent.click(screen.getByRole("button",{name:"Sair da conta"}));
 await waitFor(()=>expect(state.toastUi).toHaveBeenCalledWith(expect.objectContaining({title:"Não foi possível sair da conta",variant:"destructive"})));
 expect(screen.queryByText("Left settings")).not.toBeInTheDocument();expect(screen.getByRole("button",{name:"Sair da conta"})).toBeEnabled();
 fireEvent.click(screen.getByRole("button",{name:"Sair da conta"}));await screen.findByText("Left settings");
});
