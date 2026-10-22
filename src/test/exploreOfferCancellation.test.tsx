import { fireEvent, screen, waitFor } from "@testing-library/react";
import { forwardRef, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import Explorar from "@/pages/Explorar";
import { renderWithProviders } from "./helpers/renderWithProviders";

const pendingKey = "hypou:pending-like-item";
const pendingItem = { id: "item-1", user_id: "seller", name: "iPhone 11", market_value: 100_000 };
const emptyItems: any[] = [];
const buyer = { id: "buyer" };

vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: buyer }) }));
vi.mock("@/hooks/useRealtimeInvalidate", () => ({ useRealtimeInvalidate: vi.fn() }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast: vi.fn() }) }));
vi.mock("@/components/ScreenLayout", () => ({ default: ({ children }: { children: ReactNode }) => <main>{children}</main> }));
vi.mock("@/components/BottomNav", () => ({ default: () => null }));
vi.mock("@/components/OnboardingTour", () => ({ default: () => null }));
vi.mock("@/components/SwipeCard", () => ({ default: forwardRef<HTMLDivElement>((_, ref) => <div ref={ref} />) }));
vi.mock("@/components/SelectItemDialog", () => ({
  default: ({ open, onClose }: { open: boolean; onClose: (reason?: "create-item") => void }) =>
    open ? <div><button onClick={() => onClose()}>Cancelar oferta</button><button onClick={() => onClose("create-item")}>Cadastrar item</button></div> : null,
}));
vi.mock("@/components/GuestPromptDialog", () => ({ default: () => null }));
vi.mock("@/components/ui/sheet", () => ({
  Sheet: ({ children }: { children: ReactNode }) => <>{children}</>,
  SheetContent: ({ children }: { children: ReactNode }) => <section>{children}</section>,
  SheetHeader: ({ children }: { children: ReactNode }) => <header>{children}</header>,
  SheetTitle: ({ children }: { children: ReactNode }) => <h2>{children}</h2>,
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
});
