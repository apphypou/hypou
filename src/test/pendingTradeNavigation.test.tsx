import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import PendingTradeConfirmationDialog from "@/components/PendingTradeConfirmationDialog";

const { navigate, findConversation, toast, confirmTrade, pending } = vi.hoisted(() => ({
  navigate: vi.fn(), findConversation: vi.fn(), toast: vi.fn(), confirmTrade: vi.fn(),
  pending: [] as { id: string; itemName?: string; otherUserName?: string }[],
}));
vi.mock("react-router-dom", () => ({
  useNavigate: () => navigate, useLocation: () => ({ pathname: "/explorar" }),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "sender" } }) }));
vi.mock("@/hooks/use-toast", () => ({ useToast: () => ({ toast }) }));
vi.mock("@/hooks/usePendingTradeConfirmations", () => ({
  usePendingTradeConfirmations: () => ({ data: [...pending] }),
}));
vi.mock("@/services/matchService", () => ({ confirmTrade }));
vi.mock("@/services/messageService", () => ({ getConversationIdForMatch: findConversation }));

beforeEach(() => {
  vi.clearAllMocks();
  pending.splice(0, pending.length, {
    id: "trade-needing-confirmation",
    itemName: "Monitor",
    otherUserName: "Carla",
  });
});
afterEach(cleanup);
const open = (client = new QueryClient()) => render(
  <QueryClientProvider client={client}><PendingTradeConfirmationDialog isOnline /></QueryClientProvider>,
);

it("opens the pending trade conversation instead of an unrelated proposal list", async () => {
  findConversation.mockResolvedValue("trade-conversation");
  const client = new QueryClient();
  const detailKey = ["conversation-detail", "trade-conversation", "sender"];
  const unrelatedKey = ["conversation-detail", "other-conversation", "sender"];
  client.setQueryData(detailKey, { other_confirmed: false });
  client.setQueryData(unrelatedKey, { other_confirmed: false });
  open(client);
  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  await waitFor(() => expect(navigate).toHaveBeenCalledWith("/chat/trade-conversation"));
  expect(findConversation).toHaveBeenCalledWith("trade-needing-confirmation", expect.any(AbortSignal));
  expect(client.getQueryState(detailKey)?.isInvalidated).toBe(true);
  expect(client.getQueryState(unrelatedKey)?.isInvalidated).toBe(false);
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

it("ignores a conversation lookup that finishes after the reminder was dismissed", async () => {
  let reply!: (id: string) => void;
  findConversation.mockReturnValueOnce(new Promise<string>(resolve => { reply = resolve; }));
  open();
  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  fireEvent.click(screen.getByRole("button", { name: "Agora não" }));
  expect(findConversation.mock.calls[0][1].aborted).toBe(true);
  await act(async () => reply("trade-conversation"));

  expect(screen.queryByRole("button", { name: "Ver troca" })).not.toBeInTheDocument();
  expect(navigate).not.toHaveBeenCalled();
  expect(toast).not.toHaveBeenCalled();
});

it("lets Android Back dismiss the named dialog without navigating or confirming", () => {
  open();
  const dialog = screen.getByRole("dialog", { name: "A outra pessoa confirmou a entrega" });
  expect(dialog).toHaveFocus();
  fireEvent.keyDown(document, { key: "Escape" });
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  expect(navigate).not.toHaveBeenCalled();
  expect(confirmTrade).not.toHaveBeenCalled();
});

it("closes the reminder as soon as confirmation succeeds even while lists are refreshing", async () => {
  const client = new QueryClient();
  let releaseRefresh!: () => void;
  const refreshing = new Promise<void>(resolve => { releaseRefresh = resolve; });
  const invalidate = vi.spyOn(client, "invalidateQueries").mockReturnValue(refreshing);
  confirmTrade.mockResolvedValueOnce(undefined);
  open(client);

  try {
    await act(async () => { fireEvent.click(screen.getByRole("button", { name: "Confirmar" })); });
    expect(confirmTrade).toHaveBeenCalledWith("trade-needing-confirmation", "sender");
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["match", "trade-needing-confirmation", "sender"] });
    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["conversation-detail"] });
    expect(toast).toHaveBeenCalledWith(expect.objectContaining({ title: "Troca finalizada" }));
    expect(screen.queryByRole("button", { name: "Confirmar" })).not.toBeInTheDocument();
  } finally {
    await act(async () => releaseRefresh());
  }
});

it("defers all existing reminders at once and still shows a newly pending trade", async () => {
  pending.push({ id: "second-existing-trade" });
  const client = new QueryClient();
  const view = open(client);
  fireEvent.click(screen.getByRole("button", { name: "Agora não" }));
  expect(screen.queryByRole("button", { name: "Confirmar" })).not.toBeInTheDocument();

  pending.push({ id: "new-trade" });
  view.rerender(<QueryClientProvider client={client}><PendingTradeConfirmationDialog isOnline /></QueryClientProvider>);
  findConversation.mockResolvedValue("new-chat");
  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  await waitFor(() => expect(findConversation).toHaveBeenCalledWith("new-trade", expect.any(AbortSignal)));
});

it("keeps the pending trade visible if its conversation is unavailable", async () => {
  findConversation.mockResolvedValueOnce(null).mockResolvedValueOnce("trade-conversation");
  open();
  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({
    description: "A conversa desta troca ainda não está disponível. Tente novamente.",
  })));
  expect(navigate).not.toHaveBeenCalled();

  fireEvent.click(screen.getByRole("button", { name: "Ver troca" }));
  await waitFor(() => expect(navigate).toHaveBeenCalledWith("/chat/trade-conversation"));
});

it("keeps the identified trade selected when a newer confirmation arrives", async () => {
  const client = new QueryClient();
  const view = open(client);
  expect(screen.getByRole("dialog")).toHaveTextContent("Monitor");
  expect(screen.getByRole("dialog")).toHaveTextContent("Carla");
  pending.unshift({ id: "newer-trade", itemName: "Bicicleta", otherUserName: "Ana" });
  view.rerender(<QueryClientProvider client={client}><PendingTradeConfirmationDialog isOnline /></QueryClientProvider>);
  expect(screen.getByRole("dialog")).not.toHaveTextContent("Bicicleta");
  fireEvent.click(screen.getByRole("button", { name: "Confirmar" }));
  expect(confirmTrade).toHaveBeenCalledWith("trade-needing-confirmation", "sender");
  expect(await screen.findByText("Bicicleta")).toBeVisible();
});

it("offers the conversation when there is insufficient context to confirm", () => {
  pending[0].otherUserName = undefined;
  open();
  expect(screen.queryByRole("button", { name: "Confirmar" })).not.toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Ver troca" })).toBeEnabled();
});

it("keeps a newly received reminder behind the offline boundary until reconnecting", () => {
  pending.length = 0;
  const client = new QueryClient();
  const renderReminder = (isOnline: boolean) => (
    <QueryClientProvider client={client}>
      <PendingTradeConfirmationDialog isOnline={isOnline} />
    </QueryClientProvider>
  );
  const view = render(renderReminder(false));
  pending.push({ id: "late-trade", itemName: "Monitor", otherUserName: "Carla" });
  view.rerender(renderReminder(false));
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();

  view.rerender(renderReminder(true));
  const dialog = screen.getByRole("dialog", { name: "A outra pessoa confirmou a entrega" });
  expect(dialog).toHaveTextContent("Monitor");
  view.rerender(renderReminder(false));
  expect(screen.getByRole("dialog")).toBe(dialog);
});
