import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import PendingTradeConfirmationDialog from "@/components/PendingTradeConfirmationDialog";

const { navigate, findConversation, toast } = vi.hoisted(() => ({
  navigate: vi.fn(), findConversation: vi.fn(), toast: vi.fn(),
}));
vi.mock("react-router-dom", () => ({
  useNavigate: () => navigate, useLocation: () => ({ pathname: "/explorar" }),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "sender" } }) }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
vi.mock("@/hooks/usePendingTradeConfirmations", () => ({
  usePendingTradeConfirmations: () => ({ data: [{ id: "trade-needing-confirmation" }] }),
}));
vi.mock("@/services/matchService", () => ({ confirmTrade: vi.fn() }));
vi.mock("@/services/messageService", () => ({ getConversationIdForMatch: findConversation }));

beforeEach(() => vi.clearAllMocks());
afterEach(cleanup);
const open = () => render(
  <QueryClientProvider client={new QueryClient()}><PendingTradeConfirmationDialog /></QueryClientProvider>,
);

it("opens the pending trade conversation instead of an unrelated proposal list", async () => {
  findConversation.mockResolvedValue("trade-conversation");
  open();
  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  await waitFor(() => expect(navigate).toHaveBeenCalledWith("/chat/trade-conversation"));
  expect(findConversation).toHaveBeenCalledWith("trade-needing-confirmation");
  expect(screen.queryByRole("button", { name: "Ver troca" })).not.toBeInTheDocument();
});

it("keeps the reminder available for retry when the lookup fails", async () => {
  findConversation.mockRejectedValue(new Error("Connection lost"));
  open();
  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: "destructive" })));
  expect(navigate).not.toHaveBeenCalled();
  expect(screen.getByRole("button", { name: "Ver troca" })).toBeEnabled();
});
