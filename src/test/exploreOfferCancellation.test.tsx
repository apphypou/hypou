import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import { forwardRef, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import Explorar from "@/pages/Explorar";
import { renderWithProviders } from "./helpers/renderWithProviders";

const pendingKey = "hypou:pending-like-item";
const pendingItem = { id: "item-1", user_id: "seller", proposer_id: "buyer", name: "iPhone 11", market_value: 100_000 };
const emptyItems: any[] = [];
const buyer = { id: "buyer" };
const { createProposal, toast } = vi.hoisted(() => ({ createProposal: vi.fn(), toast: vi.fn() }));
vi.mock("@/services/matchService", () => ({ createProposal }));

vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: buyer }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <main>{children}</main> }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/OnboardingTour", () => ({ default: () => null }));
vi.mock("@/components/SwipeCard", () => ({ default: forwardRef<HTMLDivElement>((_, ref) => <div ref={ref} />) }));
vi.mock("@/components/SelectItemDialog", () => ({
  default: ({ open, onClose, onConfirm }: { open: boolean; onClose: (reason?: "create-item") => void; onConfirm: (ids: string[], cash: number) => void }) =>
    open ? <div><button onClick={() => onClose()}>Cancelar oferta</button><button onClick={() => onClose("create-item")}>Cadastrar item</button><button onClick={() => onConfirm([], 100_000)}>Enviar oferta</button></div> : null,
}));
vi.mock("@/components/GuestPromptDialog", () => ({ default: () => null }));
vi.mock("@/components/ui/sheet", () => ({
  Sheet: ({ children }: { children: ReactNode }) => <>{children}</>,
  SheetContent: ({ children }: { children: ReactNode }) => <section>{children}</section>,
  SheetHeader: ({ children }: { children: ReactNode }) => <header>{children}</header>,
  SheetTitle: ({ children }: { children: ReactNode }) => <h2>{children}</h2>,
  SheetDescription: ({ children }: { children: ReactNode }) => <p>{children}</p>,
}));
vi.mock("@/components/ui/slider", () => ({ Slider: () => <div /> }));
vi.mock("@tanstack/react-query", async () => {
  const actual = await vi.importActual<typeof import("@tanstack/react-query")>("@tanstack/react-query");
  return {
    ...actual,
    useQuery: ({ queryKey }: { queryKey: string[] }) => {
      if (queryKey[0] === "explore-items" || queryKey[0] === "favorite-item-ids") return { data: emptyItems, isLoading: false };
      if (queryKey[0] === "onboarding-check") return { data: { onboarding_completed: true }, isLoading: false, isFetching: false, isError: false };
      return { data: null, isLoading: false, isFetching: false, isError: false };
    },
  };
});

describe("pending offer cancellation", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    sessionStorage.clear();
    localStorage.removeItem("hypou:disable-pending-resume");
    sessionStorage.setItem(pendingKey, JSON.stringify(pendingItem));
  });

  it("discards a cancelled offer so it cannot reappear", async () => {
    const view = renderWithProviders(<Explorar />);
    fireEvent.click(await screen.findByRole("button", { name: "Cancelar oferta" }));

    expect(sessionStorage.getItem(pendingKey)).toBeNull();
    expect(screen.queryByRole("button", { name: /Retomar oferta/ })).not.toBeInTheDocument();

    view.unmount();
    renderWithProviders(<Explorar />);
    await waitFor(() => expect(screen.queryByRole("button", { name: "Cancelar oferta" })).not.toBeInTheDocument());
  });

  it("keeps the offer only while navigating to register an item", async () => {
    renderWithProviders(<Explorar />);
    fireEvent.click(await screen.findByRole("button", { name: "Cadastrar item" }));

    expect(sessionStorage.getItem(pendingKey)).not.toBeNull();
    expect(screen.getByRole("button", { name: /Retomar oferta por iPhone 11/ })).toBeInTheDocument();
  });

  it("discards the draft when the proposal reminder is disabled", async () => {
    localStorage.setItem("hypou:disable-pending-resume", "1");
    renderWithProviders(<Explorar />);

    await waitFor(() => expect(sessionStorage.getItem(pendingKey)).toBeNull());
    expect(screen.queryByRole("button", { name: "Enviar oferta" })).not.toBeInTheDocument();
  });

  it.each([
    { ...pendingItem, proposer_id: "previous-buyer" },
    { ...pendingItem, proposer_id: undefined },
  ])("discards an offer that cannot be attributed to the current account", (draft) => {
    sessionStorage.setItem(pendingKey, JSON.stringify(draft));
    renderWithProviders(<Explorar />);

    expect(screen.queryByRole("button", { name: "Enviar oferta" })).not.toBeInTheDocument();
    expect(sessionStorage.getItem(pendingKey)).toBeNull();
  });
  it("reports a committed offer once, without waiting for unrelated reads", async () => {
    let finish!: () => void;
    createProposal.mockReturnValueOnce(new Promise<void>(resolve => { finish = resolve; }));
    const { queryClient } = renderWithProviders(<Explorar />);
    const invalidate = vi.spyOn(queryClient, "invalidateQueries").mockReturnValue(new Promise(() => {}));
    const submit = await screen.findByRole("button", { name: "Enviar oferta" });
    fireEvent.click(submit);
    fireEvent.click(submit);
    await act(async () => finish());
    expect(createProposal).toHaveBeenCalledTimes(1);
    expect(toast).toHaveBeenCalledOnce();
    expect(invalidate).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole("button", { name: "Enviar oferta" })).not.toBeInTheDocument();
  });

  it("closes an offer when the target listing becomes unavailable and refreshes Explore", async () => {
    createProposal.mockRejectedValueOnce(new Error("Item alvo indisponível"));
    const { queryClient } = renderWithProviders(<Explorar />);
    const invalidate = vi.spyOn(queryClient, "invalidateQueries");
    fireEvent.click(await screen.findByRole("button", { name: "Enviar oferta" }));

    await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Anúncio indisponível" })));
    expect(screen.queryByRole("button", { name: "Enviar oferta" })).not.toBeInTheDocument();
    expect(sessionStorage.getItem(pendingKey)).toBeNull();
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["explore-items", "buyer"] });
  });

});
