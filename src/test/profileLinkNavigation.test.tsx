import { StrictMode } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";
import AuthRedirectHandler from "@/components/AuthRedirectHandler";

const native = vi.hoisted(() => ({
  getLaunchUrl: vi.fn(),
  addListener: vi.fn(),
  toast: vi.fn(),
  user: { id: "viewer" },
}));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => true } }));
vi.mock("@capacitor/app", () => ({ App: native }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: native.user }) }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: native.toast }) }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {} }));
const id = "00000000-0000-4000-8000-000000000001";
const Profile = () => <h1>Perfil {useParams().userId}</h1>;
beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
  native.getLaunchUrl.mockResolvedValue(undefined);
  native.addListener.mockResolvedValue({ remove: vi.fn() });
});

it.each(["cold", "warm"])("opens a shared profile from a %s native link", async (state) => {
  const url = `https://app.hypou.app/usuario/${id}`;
  if (state === "cold") native.getLaunchUrl.mockResolvedValue({ url });
  render(<MemoryRouter initialEntries={["/explorar"]}>
    <AuthRedirectHandler />
    <Routes>
      <Route path="/explorar" element={<h1>Explorar</h1>} />
      <Route path="/usuario/:userId" element={<Profile />} />
    </Routes>
  </MemoryRouter>);
  await waitFor(() => expect(native.addListener).toHaveBeenCalledWith("appUrlOpen", expect.any(Function)));
  if (state === "warm") native.addListener.mock.calls[0][1]({ url });
  expect(await screen.findByRole("heading", { name: `Perfil ${id}` })).toBeInTheDocument();
  expect(native.toast).not.toHaveBeenCalled();
});

it("keeps a delayed cold profile link through effect cleanup and the initial login redirect", async () => {
  let launch!: (url: { url: string }) => void;
  const pending = new Promise<{url:string}>(resolve => { launch = resolve; });
  native.getLaunchUrl.mockReturnValue(pending);
  render(<StrictMode><MemoryRouter initialEntries={["/"]}>
    <AuthRedirectHandler />
    <Routes><Route path="/" element={<h1>Início</h1>} /><Route path="/explorar" element={<h1>Explorar</h1>} /><Route path="/usuario/:userId" element={<Profile />} /></Routes>
  </MemoryRouter></StrictMode>);
  launch({url:`hypou://usuario/${id}`});
  expect(await screen.findByRole("heading", {name:`Perfil ${id}`})).toBeInTheDocument();
});
