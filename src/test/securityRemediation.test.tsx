import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { afterEach, expect, it, vi } from "vitest";
import ListaEspera from "@/pages/ListaEspera";
import { passwordValidationError } from "@/lib/passwordPolicy";

const { rpc, toast } = vi.hoisted(() => ({ rpc: vi.fn(), toast: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { rpc } }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
afterEach(() => vi.clearAllMocks());

it("confirms the minimal waitlist response without printing position or personal referral data", async () => {
  rpc.mockResolvedValue({ data: { accepted: true }, error: null });
  const client = new QueryClient({ defaultOptions: { queries: { enabled: false, retry: false } } });
  render(<QueryClientProvider client={client}><MemoryRouter><ListaEspera /></MemoryRouter></QueryClientProvider>);
  const email = screen.getByRole("textbox");
  fireEvent.change(email, { target: { value: "synthetic@example.invalid" } });
  fireEvent.submit(email.closest("form")!);
  await waitFor(() => expect(screen.getByText("Obrigado pelo interesse! Seu pedido de cadastro foi recebido.")).toBeVisible());
  expect(rpc).toHaveBeenCalledWith("join_waitlist", { p_email: "synthetic@example.invalid", p_referred_by: null });
  expect(screen.queryByText(/#undefined|#null|posição #|suba na fila/i)).not.toBeInTheDocument();
  await waitFor(() => expect(screen.getByText(`${window.location.origin}/lista-espera`)).toBeVisible());
});

it("rejects short or missing-character-class passwords and accepts a longer password", () => {
  expect(passwordValidationError("Abc12345")).toMatch(/12 caracteres/);
  expect(passwordValidationError("abcdefghijkl")).toMatch(/letras e números/);
  expect(passwordValidationError("123456789012")).toMatch(/letras e números/);
  expect(passwordValidationError("LongaSenha123")).toBeNull();
});
