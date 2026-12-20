import { AuthRetryableFetchError } from "@supabase/supabase-js";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import ConfirmarCodigo from "@/pages/ConfirmarCodigo";

const auth = vi.hoisted(() => ({ verifyOtp: vi.fn(), getSession: vi.fn(), resend: vi.fn(), toast: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { auth } }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: auth.toast }) }));

beforeEach(() => {
  vi.resetAllMocks();
  vi.stubGlobal("ResizeObserver", class { observe() {} unobserve() {} disconnect() {} });
  auth.getSession.mockResolvedValue({ data: { session: null } });
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

function openConfirmation(code = "123456") {
  render(
    <MemoryRouter initialEntries={["/confirmar-codigo?email=qa%40hypou.local"]}>
      <Routes>
        <Route path="/confirmar-codigo" element={<ConfirmarCodigo />} />
        <Route path="/login" element={<h1>Login</h1>} />
        <Route path="/onboarding" element={<h1>Onboarding</h1>} />
      </Routes>
    </MemoryRouter>,
  );
  if (code) fireEvent.change(screen.getByRole("textbox"), { target: { value: code } });
}

it("keeps the code available for an explicit retry and offers login after a lost confirmation response", async () => {
  auth.verifyOtp.mockResolvedValueOnce({ error: new AuthRetryableFetchError("Signal timed out", 0) });
  openConfirmation();
  const link = await screen.findByRole("link", { name: "Ir para o login" });
  expect(link).toHaveAttribute("href", "/login");
  expect(screen.getByRole("textbox")).toHaveValue("123456");
  expect(auth.verifyOtp).toHaveBeenCalledOnce();

  auth.verifyOtp.mockResolvedValueOnce({ error: null });
  fireEvent.click(screen.getByRole("button", { name: "Confirmar" }));
  expect(await screen.findByRole("heading", { name: "Onboarding" })).toBeInTheDocument();
  expect(auth.verifyOtp).toHaveBeenCalledTimes(2);
  expect(auth.verifyOtp).toHaveBeenLastCalledWith({ email: "qa@hypou.local", token: "123456", type: "signup" });
});

it("clears a rejected code and keeps the ordinary invalid-code message", async () => {
  auth.verifyOtp.mockResolvedValueOnce({ error: new Error("invalid code") });
  openConfirmation();
  await waitFor(() => expect(auth.toast).toHaveBeenCalledWith(expect.objectContaining({
    description: "Código inválido. Confere os dígitos.",
  })));
  expect(screen.getByRole("textbox")).toHaveValue("");
  expect(screen.queryByRole("link", { name: "Ir para o login" })).not.toBeInTheDocument();
});

it("keeps resend disabled while the current code is being verified", async () => {
  auth.verifyOtp.mockReturnValueOnce(new Promise(() => {}));
  openConfirmation();
  expect(await screen.findByRole("button", { name: "Confirmando..." })).toBeDisabled();
  expect(screen.getByRole("button", { name: "Não recebi o código — reenviar" })).toBeDisabled();
  expect(auth.resend).not.toHaveBeenCalled();
});

it("keeps the code field disabled while a replacement code is being requested", async () => {
  auth.resend.mockReturnValueOnce(new Promise(() => {}));
  openConfirmation("");
  fireEvent.click(screen.getByRole("button", { name: "Não recebi o código — reenviar" }));
  expect(await screen.findByRole("button", { name: "Enviando..." })).toBeDisabled();
  expect(screen.getByRole("textbox")).toBeDisabled();
  expect(auth.verifyOtp).not.toHaveBeenCalled();
});
