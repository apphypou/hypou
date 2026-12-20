import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter, Route, Routes } from "react-router-dom";

const { updateProfile, toast } = vi.hoisted(() => ({ updateProfile: vi.fn(), toast: vi.fn() }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "onboarding-user" } }) }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
vi.mock("@/services/profileService", () => ({ updateProfile, uploadAvatar: vi.fn(), saveUserCategories: vi.fn().mockResolvedValue(undefined) }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/components/LocationSearch", () => ({ default: () => null }));
vi.mock("framer-motion", () => ({
  motion: {
    div: ({ children, className }: { children: React.ReactNode; className?: string }) => <div className={className}>{children}</div>,
    p: ({ children }: { children: React.ReactNode }) => <p>{children}</p>,
  },
  AnimatePresence: ({ children }: { children: React.ReactNode }) => children,
}));
import Perfil from "@/pages/Perfil";

beforeEach(() => { vi.clearAllMocks(); updateProfile.mockResolvedValue({ onboarding_completed: true }); });
afterEach(cleanup);

function renderOnboarding() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><MemoryRouter initialEntries={["/perfil"]}><Routes>
    <Route path="/perfil" element={<Perfil />} />
    <Route path="/explorar" element={<p>Destino explorar</p>} />
    <Route path="/novo-item" element={<p>Destino novo item</p>} />
  </Routes></MemoryRouter></QueryClientProvider>);
  return client;
}

async function reachFinalStep() {
  const client = renderOnboarding();
  fireEvent.change(screen.getByPlaceholderText("Ex: Alessandro Silva"), { target: { value: "Pessoa QA" } });
  fireEvent.click(screen.getByRole("button", { name: /PRÓXIMO/i }));
  fireEvent.click(await screen.findByRole("button", { name: "Eletrônicos" }));
  fireEvent.click(screen.getByRole("button", { name: /PRÓXIMO/i }));
  await screen.findByRole("button", { name: /EXPLORAR TROCAS/i });
  return client;
}

it("opens the native file input from a named avatar button", () => {
  renderOnboarding();
  const input = document.querySelector<HTMLInputElement>('input[type="file"]')!;
  const open = vi.spyOn(input, "click");
  fireEvent.click(screen.getByRole("button", { name: "Adicionar foto de perfil" }));
  expect(open).toHaveBeenCalledOnce();
});

it.each([
  [/EXPLORAR TROCAS/i, "Destino explorar"],
  [/Cadastrar meu primeiro item/i, "Destino novo item"],
])("persists completion before opening the selected destination: %s", async (button, destination) => {
  const client = await reachFinalStep();
  fireEvent.click(screen.getByRole("button", { name: button }));
  expect(await screen.findByText(destination)).toBeInTheDocument();
  expect(updateProfile).toHaveBeenLastCalledWith("onboarding-user", { onboarding_completed: true });
  expect(client.getQueryData(["profile-onboarding", "onboarding-user"])).toEqual({ onboarding_completed: true });
  expect(toast).not.toHaveBeenCalled();
});

it("keeps the final screen on a save failure and allows an explicit retry", async () => {
  const client = await reachFinalStep();
  updateProfile.mockRejectedValueOnce(new Error("Failed to fetch"));
  fireEvent.click(screen.getByRole("button", { name: /EXPLORAR TROCAS/i }));
  await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Erro ao finalizar" })));
  expect(screen.queryByText("Destino explorar")).not.toBeInTheDocument();
  expect(client.getQueryData(["profile-onboarding", "onboarding-user"])).toBeUndefined();
  const retry = screen.getByRole("button", { name: /EXPLORAR TROCAS/i });
  await waitFor(() => expect(retry).toBeEnabled());
  fireEvent.click(retry);
  expect(await screen.findByText("Destino explorar")).toBeInTheDocument();
});
