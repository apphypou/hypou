import { act, cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { useState } from "react";
import AndroidBackHandler from "@/components/AndroidBackHandler";
import OfflineScreen from "@/components/OfflineScreen";
import { Sheet, SheetContent, SheetDescription, SheetTitle } from "@/components/ui/sheet";

const native = vi.hoisted(() => ({ platform: "android", back: undefined as undefined | ((event: { canGoBack: boolean }) => void), remove: vi.fn(), exit: vi.fn() }));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => native.platform !== "web", getPlatform: () => native.platform } }));
vi.mock("@capacitor/app", () => ({ App: { addListener: vi.fn(async (_: string, handler: typeof native.back) => { native.back = handler; return { remove: native.remove }; }), exitApp: native.exit } }));

function Profile() {
  const [open, setOpen] = useState(true);
  const location = useLocation();
  return <><span>{location.pathname}</span><Sheet open={open} onOpenChange={setOpen}><SheetContent side="bottom"><SheetTitle>Novo desejo</SheetTitle><SheetDescription>Formulário local</SheetDescription></SheetContent></Sheet></>;
}
beforeEach(() => { native.platform = "android"; native.back = undefined; native.remove.mockReset(); native.exit.mockReset(); });
afterEach(cleanup);

it("closes the real Radix sheet before navigating away from the profile", async () => {
  render(<MemoryRouter initialEntries={["/explorar", "/meu-perfil"]}><AndroidBackHandler /><Routes><Route path="/meu-perfil" element={<Profile />} /><Route path="/explorar" element={<span>Explorar</span>} /></Routes></MemoryRouter>);
  await waitFor(() => expect(native.back).toBeDefined());
  act(() => native.back!({ canGoBack: true }));
  await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  expect(screen.getByText("/meu-perfil")).toBeInTheDocument();
  expect(native.exit).not.toHaveBeenCalled();
});
it("uses route history after overlays have closed", async () => {
  render(<MemoryRouter initialEntries={["/explorar", "/meu-perfil"]}><AndroidBackHandler /><Routes><Route path="/meu-perfil" element={<span>Perfil</span>} /><Route path="/explorar" element={<span>Explorar</span>} /></Routes></MemoryRouter>);
  await waitFor(() => expect(native.back).toBeDefined());
  act(() => native.back!({ canGoBack: true }));
  expect(screen.getByText("Explorar")).toBeInTheDocument();
});
it("does not navigate or dismiss a form behind the offline screen", async () => {
  function App({ offline }: { offline: boolean }) {
    return <MemoryRouter initialEntries={["/explorar", "/meu-perfil"]}>
      <AndroidBackHandler />
      <Routes>
        <Route path="/meu-perfil" element={<Profile />} />
        <Route path="/explorar" element={<span>Explorar</span>} />
      </Routes>
      {offline && <OfflineScreen onRetry={() => false} />}
    </MemoryRouter>;
  }
  const view = render(<App offline />);
  await waitFor(() => expect(native.back).toBeDefined());
  act(() => native.back!({ canGoBack: true }));
  expect(screen.getByText("Novo desejo")).toBeInTheDocument();
  expect(screen.queryByRole("dialog", { name: "Novo desejo" })).not.toBeInTheDocument();
  expect(screen.queryByText("Explorar")).not.toBeInTheDocument();

  view.rerender(<App offline={false} />);
  act(() => native.back!({ canGoBack: true }));
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  act(() => native.back!({ canGoBack: true }));
  expect(screen.getByText("Explorar")).toBeInTheDocument();
});
it("leaves the app at the native history root and removes the listener on unmount", async () => {
  const view = render(<MemoryRouter><AndroidBackHandler /></MemoryRouter>);
  await waitFor(() => expect(native.back).toBeDefined());
  act(() => native.back!({ canGoBack: false }));
  expect(native.exit).toHaveBeenCalledOnce();
  view.unmount();expect(native.remove).toHaveBeenCalledOnce();
});
it.each(["ios", "web"])("preserves the existing %s navigation", async platform => {
  native.platform = platform;
  render(<MemoryRouter><AndroidBackHandler /></MemoryRouter>);
  await act(async () => {});
  expect(native.back).toBeUndefined();
});
it('closes an expanded product detail before leaving Explore', async () => {
  function Detail() {
    const [open, setOpen] = useState(true);
    return <><span>Explorar atual</span>{open && <button data-native-back onClick={() => setOpen(false)}>Recolher</button>}</>;
  }
  render(<MemoryRouter initialEntries={['/meu-perfil', '/explorar']}><AndroidBackHandler /><Routes><Route path="/explorar" element={<Detail />} /><Route path="/meu-perfil" element={<span>Perfil anterior</span>} /></Routes></MemoryRouter>);
  await waitFor(() => expect(native.back).toBeDefined());
  act(() => native.back!({ canGoBack: true }));
  expect(screen.getByText('Explorar atual')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Recolher' })).not.toBeInTheDocument();
  expect(native.exit).not.toHaveBeenCalled();
});
