import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { AuthApiError, AuthRetryableFetchError } from "@supabase/supabase-js";
import AuthRedirectHandler from "@/components/AuthRedirectHandler";
import ResetPassword from "@/pages/ResetPassword";

const native = vi.hoisted(() => ({ launch: vi.fn(), listen: vi.fn(), exchange: vi.fn(), resend: vi.fn(), update: vi.fn(), verify: vi.fn(), toast: vi.fn() }));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => true } }));
vi.mock("@capacitor/app", () => ({ App: { getLaunchUrl: native.launch, addListener: native.listen } }));
vi.mock("@capacitor/browser", () => ({ Browser: { close: vi.fn(async () => {}) } }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: null }) }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: native.toast }) }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { auth: {
  exchangeCodeForSession: native.exchange,
  resetPasswordForEmail: native.resend,
  updateUser: native.update,
  verifyOtp: native.verify,
  onAuthStateChange: () => ({ data: { subscription: { unsubscribe: vi.fn() } } }),
} } }));
const url = "hypou://auth-callback/reset-password?code=local-pkce-code";
function mount(path: string) {
  render(<MemoryRouter initialEntries={[path]}><AuthRedirectHandler /><Routes>
    <Route path="/login" element={<h1>Login</h1>} />
    <Route path="/reset-password" element={<ResetPassword />} />
    <Route path="/admin/reset-password" element={<ResetPassword admin />} />
  </Routes></MemoryRouter>);
}
beforeEach(() => {
  vi.clearAllMocks();localStorage.clear();
  vi.stubGlobal("ResizeObserver", class { observe() {} unobserve() {} disconnect() {} });
  localStorage.setItem("hypou:oauth-pending", String(Date.now()));
  native.launch.mockResolvedValue(undefined);
  native.listen.mockResolvedValue({ remove: vi.fn() });
  native.exchange.mockResolvedValue({ data: { session: { user: { id: "qa" } } }, error: null });
  native.resend.mockResolvedValue({ error: null });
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

it("asks for a new recovery email after a connection failure during the code exchange", async () => {
  native.exchange.mockResolvedValue({ error: new AuthRetryableFetchError("Signal timed out", 0) });
  mount("/reset-password?email=qa%40hypou.local");
  await waitFor(() => expect(native.listen).toHaveBeenCalledWith("appUrlOpen", expect.any(Function)));
  await act(async () => native.listen.mock.calls[0][1]({ url }));
  expect(native.toast).toHaveBeenCalledWith(expect.objectContaining({
    description: "Não foi possível confirmar o link. Solicite um novo e-mail de recuperação.",
  }));
  expect(screen.queryByRole("button", { name: "Salvar nova senha" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Não recebi o código — reenviar" }));
  expect(native.resend).toHaveBeenCalledOnce();
  expect(native.exchange).toHaveBeenCalledOnce();
});

it("resends to the current email without leaving the recovery code screen", async () => {
  mount("/reset-password?email=qa%40hypou.local");
  fireEvent.click(await screen.findByText("Não recebi o código — reenviar"));
  expect(native.resend).toHaveBeenCalledOnce();
  expect(native.resend).toHaveBeenCalledWith("qa@hypou.local", { redirectTo: "hypou://auth-callback/reset-password" });
  expect(await screen.findByRole("button", { name: /Reenviar em \d+s/ })).toBeDisabled();
  expect(screen.getByText("Código de recuperação")).toBeInTheDocument();
});

it("explains a lost password update response and reports when the same password is already active", async () => {
  native.launch.mockResolvedValue({ url });
  native.update
    .mockResolvedValueOnce({ error: new AuthRetryableFetchError("Signal timed out", 0) })
    .mockResolvedValueOnce({ error: new AuthApiError("New password should be different from the old password", 422, "same_password") });
  mount("/login");
  const password = await screen.findByPlaceholderText("Nova senha (mín. 12 caracteres)");
  fireEvent.change(password, { target: { value: "NextPassword12" } });
  fireEvent.change(screen.getByPlaceholderText("Confirmar nova senha"), { target: { value: "NextPassword12" } });
  const save = screen.getByRole("button", { name: "Salvar nova senha" });
  fireEvent.click(save);
  await waitFor(() => expect(native.toast).toHaveBeenCalledWith(expect.objectContaining({
    description: "Não foi possível confirmar a alteração. A senha pode já ter sido atualizada.",
  })));
  expect(native.update).toHaveBeenCalledOnce();
  expect(save).toBeEnabled();
  expect(password).toHaveValue("NextPassword12");

  fireEvent.click(save);
  await waitFor(() => expect(native.toast).toHaveBeenCalledWith(expect.objectContaining({
    description: "Essa senha já está em uso.",
  })));
  expect(native.update).toHaveBeenCalledTimes(2);
});

it("keeps the submitted password fields stable until saving finishes", async () => {
  native.launch.mockResolvedValue({ url });
  let finish!: (result: { error: Error }) => void;
  native.update.mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
  mount("/login");
  const password = await screen.findByPlaceholderText("Nova senha (mín. 12 caracteres)");
  const confirmation = screen.getByPlaceholderText("Confirmar nova senha");
  fireEvent.change(password, { target: { value: "NextPassword12" } });
  fireEvent.change(confirmation, { target: { value: "NextPassword12" } });
  fireEvent.click(screen.getByRole("button", { name: "Salvar nova senha" }));

  expect(password).toBeDisabled();
  expect(confirmation).toBeDisabled();
  expect(native.update).toHaveBeenCalledExactlyOnceWith({ password: "NextPassword12" });
  await act(async () => finish({ error: new AuthRetryableFetchError("Signal timed out", 0) }));
  expect(password).toBeEnabled();
  expect(confirmation).toBeEnabled();
});

it("accepts an emailed recovery code on the admin reset page", async () => {
  native.verify.mockResolvedValue({ error: null });
  mount("/admin/reset-password");
  fireEvent.change(screen.getByRole("textbox", { name: "E-mail da conta" }), { target: { value: "admin@hypou.local" } });
  fireEvent.change(screen.getByLabelText("Código de recuperação"), { target: { value: "123456" } });
  expect(await screen.findByRole("button", { name: "Salvar nova senha" })).toBeInTheDocument();
  expect(native.verify).toHaveBeenCalledWith({ email: "admin@hypou.local", token: "123456", type: "recovery" });
});
