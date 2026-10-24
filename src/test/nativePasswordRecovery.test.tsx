import { act, cleanup, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import AuthRedirectHandler from "@/components/AuthRedirectHandler";
import ResetPassword from "@/pages/ResetPassword";

const native = vi.hoisted(() => ({ launch: vi.fn(), listen: vi.fn(), exchange: vi.fn(), toast: vi.fn() }));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => true } }));
vi.mock("@capacitor/app", () => ({ App: { getLaunchUrl: native.launch, addListener: native.listen } }));
vi.mock("@capacitor/browser", () => ({ Browser: { close: vi.fn(async () => {}) } }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: null }) }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: native.toast }) }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { auth: {
  exchangeCodeForSession: native.exchange,
  onAuthStateChange: () => ({ data: { subscription: { unsubscribe: vi.fn() } } }),
} } }));
const url = "hypou://auth-callback/reset-password?code=local-pkce-code";
function mount(path: string) {
  render(<MemoryRouter initialEntries={[path]}><AuthRedirectHandler /><Routes>
    <Route path="/login" element={<h1>Login</h1>} />
    <Route path="/reset-password" element={<ResetPassword />} />
  </Routes></MemoryRouter>);
}
beforeEach(() => {
  vi.clearAllMocks();localStorage.clear();
  vi.stubGlobal("ResizeObserver", class { observe() {} unobserve() {} disconnect() {} });
  localStorage.setItem("hypou:oauth-pending", String(Date.now()));
  native.launch.mockResolvedValue(undefined);
  native.listen.mockResolvedValue({ remove: vi.fn() });
  native.exchange.mockResolvedValue({ data: { session: { user: { id: "qa" } } }, error: null });
});
afterEach(() => { cleanup();vi.unstubAllGlobals(); });
it.each(["cold", "warm"])("opens the password form after a verified %s PKCE recovery callback", async mode => {
  if (mode === "cold") native.launch.mockResolvedValue({ url });
  mount(mode === "cold" ? "/login" : "/reset-password?email=qa%40hypou.local");
  await waitFor(() => expect(native.listen).toHaveBeenCalledWith("appUrlOpen", expect.any(Function)));
  if (mode === "warm") await act(async () => native.listen.mock.calls[0][1]({ url }));
  expect(await screen.findByRole("button", { name: "Salvar nova senha" })).toBeInTheDocument();
  expect(native.exchange).toHaveBeenCalledWith("local-pkce-code");
  expect(screen.queryByText("Código de recuperação")).not.toBeInTheDocument();
});
it("does not trust a query-string claim of recovery verification", async () => {
  mount("/reset-password?passwordRecoveryVerified=true");
  expect(await screen.findByText("Código de recuperação")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Salvar nova senha" })).not.toBeInTheDocument();
});
it("does not open the password form when the PKCE exchange is rejected", async () => {
  native.exchange.mockResolvedValue({ data: { session: null }, error: new Error("expired code") });
  native.launch.mockResolvedValue({ url });mount("/login");
  await waitFor(() => expect(native.toast).toHaveBeenCalled());
  expect(screen.queryByRole("button", { name: "Salvar nova senha" })).not.toBeInTheDocument();
});
