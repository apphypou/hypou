import { cleanup, createEvent, fireEvent, screen, within, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { renderWithProviders } from "./helpers/renderWithProviders";
import MeuPerfil from "@/pages/MeuPerfil";

const state = vi.hoisted(() => ({ navigate: vi.fn(), remove: vi.fn(), refetch: vi.fn(), toast: vi.fn() }));
vi.mock("react-router-dom", async (original) => ({ ...await original<typeof import("react-router-dom")>(), useNavigate: () => state.navigate }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: state.toast }) }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "owner" } }) }));
vi.mock("@/hooks/useProfile", () => ({ useProfile: () => ({
  profile: { display_name: "Owner" }, stats: {},
  items: [{ id: "item-1", name: "Bicicleta", market_value: 100, item_images: [] }],
  refetchProfile: vi.fn(), refetchItems: state.refetch,
}) }));
vi.mock("@/hooks/useRatings", () => ({ useUserRatingsList: () => ({ data: [] }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/MediaViewerDialog", () => ({ default: () => null }));
vi.mock("@/services/itemService", () => ({ softDeleteItem: state.remove }));

beforeEach(() => { vi.clearAllMocks(); state.remove.mockReset().mockResolvedValue(undefined); });
afterEach(cleanup);

async function openMenu() {
  renderWithProviders(<MeuPerfil />);
  const trigger = screen.getByRole("button", { name: "Opções para Bicicleta" });
  fireEvent.keyDown(trigger, { key: "ArrowDown" });
  return screen.findByRole("menuitem", { name: "Excluir item" });
}

it("clicking delete opens confirmation without navigating or deleting, and cancel preserves the item", async () => {
  fireEvent.click(await openMenu());
  const dialog = screen.getByRole("alertdialog");
  expect(state.navigate).not.toHaveBeenCalled();
  expect(state.remove).not.toHaveBeenCalled();
  fireEvent.click(within(dialog).getByRole("button", { name: /cancelar/i }));
  expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument();
  expect(state.remove).not.toHaveBeenCalled();
});

it("confirmation deletes only the selected item without opening edit", async () => {
  fireEvent.click(await openMenu());
  fireEvent.click(within(screen.getByRole("alertdialog")).getByRole("button", { name: "Remover" }));
  await waitFor(() => expect(state.remove).toHaveBeenCalledWith("item-1", "owner"));
  expect(state.navigate).not.toHaveBeenCalled();
});

it("a single touch opens confirmation even when WebKit does not synthesize a click", async () => {
  const remove = await openMenu();
  for (const type of ["pointerDown", "pointerUp"] as const) {
    const event = createEvent[type](remove);
    Object.defineProperty(event, "pointerType", { value: "touch" });
    fireEvent(remove, event);
  }
  expect(screen.getByRole("alertdialog")).toBeInTheDocument();
  expect(state.navigate).not.toHaveBeenCalled();
  expect(state.remove).not.toHaveBeenCalled();
});

it("edit menu and card still open the selected item", async () => {
  await openMenu();
  fireEvent.click(screen.getByRole("menuitem", { name: "Editar item" }));
  expect(state.navigate).toHaveBeenCalledTimes(1);
  expect(state.navigate).toHaveBeenCalledWith("/editar-item/item-1");
  state.navigate.mockClear();
  fireEvent.click(screen.getByText("Bicicleta"));
  expect(state.navigate).toHaveBeenCalledWith("/editar-item/item-1");
});

it("acknowledges deletion even when the profile item list cannot refresh", async () => {
  state.refetch.mockReturnValueOnce(new Promise(() => {}));
  fireEvent.click(await openMenu());
  fireEvent.click(within(screen.getByRole("alertdialog")).getByRole("button", { name: "Remover" }));

  await waitFor(() => expect(state.toast).toHaveBeenCalledWith({ title: "Item removido!" }));
  expect(state.remove).toHaveBeenCalledExactlyOnceWith("item-1", "owner");
});

it("locks deletion of the same item until the request settles and allows retry on failure", async () => {
  let fail!: (reason: Error) => void;
  state.remove.mockReturnValueOnce(new Promise<void>((_resolve, reject) => { fail = reject; }));
  fireEvent.click(await openMenu());
  fireEvent.click(within(screen.getByRole("alertdialog")).getByRole("button", { name: "Remover" }));
  await waitFor(() => expect(state.remove).toHaveBeenCalledTimes(1));

  const options = screen.getByRole("button", { name: "Opções para Bicicleta" });
  fireEvent.keyDown(options, { key: "ArrowDown" });
  expect(await screen.findByRole("menuitem", { name: "Excluir item" })).toHaveAttribute("aria-disabled", "true");
  fail(new Error("Offline"));
  await waitFor(() => expect(screen.getByRole("menuitem", { name: "Excluir item" })).not.toHaveAttribute("aria-disabled"));
  fireEvent.click(screen.getByRole("menuitem", { name: "Excluir item" }));
  fireEvent.click(within(screen.getByRole("alertdialog")).getByRole("button", { name: "Remover" }));
  await waitFor(() => expect(state.remove).toHaveBeenCalledTimes(2));
});
