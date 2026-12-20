import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import AppUpdatePrompt from "@/components/AppUpdatePrompt";
const mock = vi.hoisted(() => ({ native: true, check: vi.fn(), open: vi.fn() }));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => mock.native } }));
vi.mock("@/services/storeUpdateService", () => ({ checkForStoreUpdate: mock.check, openUpdateStore: mock.open }));
const update = { key: "ios:1.1.4", store: "App Store" };
beforeEach(() => {
  mock.native = true; mock.check.mockReset().mockResolvedValue(update); mock.open.mockReset().mockResolvedValue(undefined);
  vi.spyOn(navigator, "onLine", "get").mockReturnValue(true);
});
afterEach(() => { vi.restoreAllMocks(); });
it("shows an optional accessible notice before login and opens the store", async () => {
  render(<AppUpdatePrompt />);
  expect(await screen.findByRole("alertdialog", { name: "Atualização disponível" })).toBeVisible();
  expect(screen.getByText(/nova versão do Hypou/)).toHaveTextContent("App Store");
  fireEvent.click(screen.getByRole("button", { name: "Atualizar" }));
  await waitFor(() => expect(mock.open).toHaveBeenCalledOnce());
  await waitFor(() => expect(screen.queryByRole("alertdialog")).toBeNull());
});
it("lets the user continue and does not repeat that version on resume", async () => {
  let now = 1000000; vi.spyOn(Date, "now").mockImplementation(() => now);
  render(<AppUpdatePrompt />); await screen.findByRole("alertdialog");
  fireEvent.click(screen.getByRole("button", { name: "Agora não" }));
  now += 300001;
  await act(async () => { window.dispatchEvent(new Event("hypou:app-resumed")); });
  expect(mock.check).toHaveBeenCalledTimes(2); expect(screen.queryByRole("alertdialog")).toBeNull();
  mock.check.mockResolvedValue({ ...update, key: "ios:1.1.5" }); now += 300001;
  await act(async () => { window.dispatchEvent(new Event("hypou:app-resumed")); });
  expect(screen.getByRole("alertdialog")).toBeVisible();
});
it("throttles repeated resume events and prevents concurrent requests", async () => {
  let resolve!: (value: typeof update) => void;
  mock.check.mockReturnValue(new Promise(r => { resolve = r; }));
  render(<AppUpdatePrompt />);
  window.dispatchEvent(new Event("hypou:app-resumed")); window.dispatchEvent(new Event("online"));
  expect(mock.check).toHaveBeenCalledOnce();
  await act(async () => { resolve(update); });
  window.dispatchEvent(new Event("hypou:app-resumed")); expect(mock.check).toHaveBeenCalledOnce();
});
it("keeps the notice actionable if opening the store fails", async () => {
  mock.open.mockRejectedValue(new Error("no handler")); render(<AppUpdatePrompt />); await screen.findByRole("alertdialog");
  fireEvent.click(screen.getByRole("button", { name: "Atualizar" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("Não foi possível abrir a loja");
  expect(screen.getByRole("button", { name: "Agora não" })).toBeEnabled();
  mock.open.mockResolvedValue(undefined); fireEvent.click(screen.getByRole("button", { name: "Atualizar" }));
  await waitFor(() => expect(screen.queryByRole("alertdialog")).toBeNull());
});
it("stays silent when no update exists", async () => {
  mock.check.mockResolvedValue(null); render(<AppUpdatePrompt />);
  await act(async () => {}); expect(screen.queryByRole("alertdialog")).toBeNull();
});
it("keeps a confirmed update during an inconclusive recheck", async () => {
  let now = 1000000;
  vi.spyOn(Date, "now").mockImplementation(() => now);
  render(<AppUpdatePrompt />);
  expect(await screen.findByRole("alertdialog")).toBeVisible();

  mock.check.mockResolvedValue(undefined);
  now += 300001;
  await act(async () => { window.dispatchEvent(new Event("hypou:app-resumed")); });
  expect(screen.getByRole("alertdialog")).toBeVisible();

  mock.check.mockResolvedValue(null);
  now += 300001;
  await act(async () => { window.dispatchEvent(new Event("hypou:app-resumed")); });
  expect(screen.queryByRole("alertdialog")).toBeNull();
});
it("never checks on web", () => {
  mock.native = false; render(<AppUpdatePrompt />); expect(mock.check).not.toHaveBeenCalled();
});
it("rechecks after regaining connectivity without blocking offline startup", async () => {
  const online = vi.spyOn(navigator, "onLine", "get").mockReturnValue(false);
  render(<AppUpdatePrompt />); expect(mock.check).not.toHaveBeenCalled(); online.mockReturnValue(true);
  await act(async () => { window.dispatchEvent(new Event("online")); });
  expect(await screen.findByRole("alertdialog")).toBeVisible();
});
it("ignores completion and removes event handlers after unmount", async () => {
  let resolve!: (value: typeof update) => void; mock.check.mockReturnValue(new Promise(r => { resolve = r; }));
  const {unmount} = render(<AppUpdatePrompt />); unmount();
  await act(async () => { resolve(update); window.dispatchEvent(new Event("hypou:app-resumed")); });
  expect(mock.check).toHaveBeenCalledOnce(); expect(screen.queryByRole("alertdialog")).toBeNull();
});
it("names the Play Store for an Android update", async () => {
  mock.check.mockResolvedValue({ key: "android:20", store: "Play Store" }); render(<AppUpdatePrompt />);
  expect(await screen.findByRole("alertdialog")).toHaveTextContent("Play Store");
});
