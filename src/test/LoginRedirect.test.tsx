import { fireEvent, screen, waitFor } from "@testing-library/react";
import { Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import Login from "@/pages/Login";
import { renderWithProviders } from "@/test/helpers/renderWithProviders";

const { signIn, startOAuthSignIn } = vi.hoisted(() => ({
  signIn: vi.fn(),
  startOAuthSignIn: vi.fn(),
}));

vi.mock("@/hooks/useAuth", () => ({
  useAuth: () => ({ signIn }),
}));

vi.mock("@/hooks/use-toast", () => ({
  useToast: () => ({ toast: vi.fn() }),
}));

vi.mock("@/lib/oauth", () => ({ startOAuthSignIn }));

describe("Login redirect", () => {
  beforeEach(() => {
    signIn.mockReset();
    startOAuthSignIn.mockReset();
    localStorage.clear();
    window.history.replaceState({}, "", "/login?redirect=%2Fconfiguracoes");
  });

  it.each(["email", "google"])("opens the shared profile after %s login", async (method) => {
    signIn.mockResolvedValue({ error: null });
    startOAuthSignIn.mockResolvedValue({ error: null, authenticated: true });
    const profile = "/usuario/00000000-0000-4000-8000-000000000001";
    renderWithProviders(<Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/usuario/:userId" element={<div>Perfil compartilhado</div>} />
      <Route path="/explorar" element={<div>Explorar</div>} />
    </Routes>, { route: `/login?redirect=${encodeURIComponent(profile)}` });
    if (method === "email") {
      fireEvent.change(screen.getByRole("textbox", { name: "Seu e-mail" }), { target: { value: "teste@hypou.app" } });
      fireEvent.change(screen.getByLabelText("Sua senha"), { target: { value: "senha-segura" } });
      fireEvent.click(screen.getByRole("button", { name: "Entrar" }));
    } else {
      fireEvent.click(screen.getByRole("button", { name: "Entrar com Google" }));
    }
    expect(await screen.findByText("Perfil compartilhado")).toBeInTheDocument();
    if (method === "google") expect(startOAuthSignIn).toHaveBeenCalledWith("google", profile);
  });

  it("opens Explore after login even when the URL contains an old Settings redirect", async () => {
    signIn.mockResolvedValue({ error: null });

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/explorar" element={<div>Explorar</div>} />
        <Route path="/configuracoes" element={<div>Configurações</div>} />
      </Routes>,
      { route: "/login?redirect=%2Fconfiguracoes" },
    );

    fireEvent.change(screen.getByRole("textbox", { name: "Seu e-mail" }), {
      target: { value: "teste@hypou.app" },
    });
    fireEvent.change(screen.getByLabelText("Sua senha"), {
      target: { value: "senha-segura" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Entrar" }));

    await waitFor(() => expect(screen.getByText("Explorar")).toBeInTheDocument());
    expect(screen.queryByText("Configurações")).not.toBeInTheDocument();
  });

  it("opens Explore after social login instead of restoring an old Settings redirect", async () => {
    startOAuthSignIn.mockResolvedValue({ error: null, authenticated: true });

    renderWithProviders(
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/explorar" element={<div>Explorar</div>} />
        <Route path="/configuracoes" element={<div>Configurações</div>} />
      </Routes>,
      { route: "/login?redirect=%2Fconfiguracoes" },
    );

    fireEvent.click(screen.getByRole("button", { name: "Entrar com Google" }));

    await waitFor(() => expect(screen.getByText("Explorar")).toBeInTheDocument());
    expect(localStorage.getItem("postLoginRedirect")).toBe("/explorar");
    expect(startOAuthSignIn).toHaveBeenCalledWith("google", "/explorar");
  });
});
