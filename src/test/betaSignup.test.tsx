import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { BrowserRouter } from "react-router-dom";
import Teste from "@/pages/Teste";

const { rpc } = vi.hoisted(() => ({ rpc: vi.fn() }));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: { rpc },
}));

describe("Cadastro beta", () => {
  beforeEach(() => {
    rpc.mockReset();
  });

  it("envia nome, e-mail e plataforma somente após aceitar o aviso de privacidade", async () => {
    rpc.mockResolvedValue({ data: null, error: null });
    render(<BrowserRouter><Teste /></BrowserRouter>);

    fireEvent.change(screen.getByRole("textbox", { name: "Nome" }), { target: { value: "Ana Silva" } });
    fireEvent.change(screen.getByRole("textbox", { name: "E-mail" }), { target: { value: "ana@example.com" } });
    fireEvent.click(screen.getByRole("radio", { name: /android/i }));
    fireEvent.click(screen.getByRole("checkbox"));
    fireEvent.click(screen.getByRole("button", { name: /quero participar/i }));

    await waitFor(() => expect(rpc).toHaveBeenCalledWith("register_beta_tester", {
      p_name: "Ana Silva",
      p_email: "ana@example.com",
      p_platform: "android",
      p_privacy_accepted: true,
    }));
    expect(await screen.findByText(/cadastro recebido/i)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /entrar no grupo do whatsapp/i })).toHaveAttribute("href", "https://chat.whatsapp.com/KWTaRcCEzHcHw5xs0b9ilO");
  });

  it("direciona iPhone para a loja sem pedir cadastro", () => {
    render(<BrowserRouter><Teste /></BrowserRouter>);
    fireEvent.click(screen.getByRole("radio", { name: /iphone/i }));
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: /baixar hypou na app store/i }).length).toBeGreaterThan(0);
    expect(screen.queryByText(/beta fechado/i)).not.toBeInTheDocument();
    expect(rpc).not.toHaveBeenCalled();
  });

  it("preserva os dados e permite tentar novamente após falha de rede", async () => {
    rpc.mockRejectedValueOnce(new Error("network")).mockResolvedValueOnce({ error: null });
    render(<BrowserRouter><Teste /></BrowserRouter>);
    fireEvent.change(screen.getByRole("textbox", { name: "Nome" }), { target: { value: "Ana Silva" } });
    fireEvent.change(screen.getByRole("textbox", { name: "E-mail" }), { target: { value: "ana@example.com" } });
    fireEvent.click(screen.getByRole("checkbox"));
    fireEvent.click(screen.getByRole("button", { name: /quero participar/i }));
    expect(await screen.findByRole("alert")).toHaveTextContent(/tente novamente/i);
    expect(screen.getByRole("textbox", { name: "E-mail" })).toHaveValue("ana@example.com");
    fireEvent.click(screen.getByRole("button", { name: /quero participar/i }));
    expect(await screen.findByText(/cadastro recebido/i)).toBeInTheDocument();
  });

  it("bloqueia e-mail malformado sem chamar o servidor", () => {
    render(<BrowserRouter><Teste /></BrowserRouter>);
    fireEvent.change(screen.getByRole("textbox", { name: "Nome" }), { target: { value: "Ana" } });
    fireEvent.change(screen.getByRole("textbox", { name: "E-mail" }), { target: { value: "ana@" } });
    fireEvent.click(screen.getByRole("checkbox"));
    fireEvent.click(screen.getByRole("button", { name: /quero participar/i }));
    expect(screen.getByRole("alert")).toHaveTextContent(/confira seu e-mail/i);
    expect(rpc).not.toHaveBeenCalled();
  });

  it("bloqueia envio sem aceite", () => {
    render(<BrowserRouter><Teste /></BrowserRouter>);
    fireEvent.click(screen.getByRole("button", { name: /quero participar/i }));

    expect(rpc).not.toHaveBeenCalled();
    expect(screen.getByRole("alert")).toHaveTextContent(/informe seu nome/i);
  });
});
