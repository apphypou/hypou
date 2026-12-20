import { act, fireEvent, screen, waitFor } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import { useLocation, useNavigate } from "react-router-dom";
import Matches from "@/pages/Matches";
import { renderWithProviders } from "./helpers/renderWithProviders";

const state = vi.hoisted(() => ({ matches: [] as unknown[], nextError: false, refreshing: false, retry: vi.fn(), next: vi.fn(), focused: {} as Record<string, unknown>, retryFocused: vi.fn(), live: {} as Record<string, unknown>, accept: vi.fn(), reject: vi.fn(), confirm: vi.fn(), cancel: vi.fn(), detail: vi.fn() }));
vi.mock("@/services/matchService", async original => ({ ...await original<object>(), acceptProposal: state.accept, rejectProposal: state.reject, confirmTrade: state.confirm, cancelProposal: state.cancel, getMatch: state.detail }));
const findChat = vi.hoisted(() => vi.fn());
vi.mock("@/services/messageService", async original => ({
  ...await original<object>(),
  getConversationIdForMatch: findChat,
}));
vi.mock("@/hooks/useRatings", () => ({ useMatchRating: () => ({ data: null }) }));
vi.mock("@/components/RatingDialog", () => ({
  default: ({ open, onClose }: { open: boolean; onClose: () => void }) =>
    open ? <button onClick={onClose}>Pular avaliação</button> : null,
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "me" } }) }));
vi.mock("@/components/BottomNav", () => ({ default: () => <nav aria-label="Navegação principal" /> }));
vi.mock("@/hooks/useMatches", () => ({
  useMatch: (_id: string | null, live = false) => live ? state.live : state.focused,
  useMatches: () => ({
    data: state.matches, isError: true, refetch: state.retry,
    hasNextPage: state.nextError || state.refreshing, isFetching: state.refreshing, isFetchNextPageError: state.nextError, fetchNextPage: state.next,
  }),
}));
Object.defineProperty(HTMLElement.prototype, "scrollIntoView", { configurable: true, value: vi.fn() });
beforeEach(() => {
  vi.clearAllMocks();
  findChat.mockReset();
  state.matches = [];
  state.nextError = false;
  state.refreshing = false;
  state.focused = {};
  state.live = {};
});

it("distinguishes a first-page failure from an empty trade inbox", () => {
  renderWithProviders(<Matches />);
  expect(screen.getByText("Não foi possível carregar as propostas.")).toBeInTheDocument();
  expect(screen.queryByText("Nenhuma proposta por enquanto")).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(state.retry).toHaveBeenCalledOnce();
});

it("retains loaded proposals and retries only the failed page", () => {
  state.matches = [{
    id: "match", status: "proposal", my_item_side: "b",
    created_at: "2026-10-21T00:00:00Z", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  state.nextError = true;
  renderWithProviders(<Matches />);
  expect(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ })).toBeInTheDocument();
  expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar mais propostas.");
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(state.next).toHaveBeenCalledOnce();
  expect(state.retry).not.toHaveBeenCalled();
});

it("cancels a chat lookup when leaving the proposal and allows a fresh lookup", async () => {
  let rejectLookup!: (error: Error) => void;
  findChat.mockReturnValueOnce(new Promise<string>((_, reject) => { rejectLookup = reject; }))
    .mockResolvedValueOnce("chat");
  state.matches = [{
    id: "match", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  function Route() { return <output>{useLocation().pathname}</output>; }
  renderWithProviders(<><Matches /><Route /></>, { route: "/partidas" });
  const proposal = () => screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ });
  fireEvent.click(proposal());
  fireEvent.click(screen.getByRole("button", { name: "Chat" }));
  fireEvent.click(screen.getByRole("button", { name: "Voltar às propostas" }));
  expect(findChat.mock.calls[0][1]?.aborted).toBe(true);

  fireEvent.click(proposal());
  fireEvent.click(screen.getByRole("button", { name: "Chat" }));
  await act(async () => rejectLookup(new Error("resposta antiga")));
  expect(await screen.findByText("/chat/chat")).toBeInTheDocument();
  expect(findChat).toHaveBeenCalledTimes(2);
});

it("keeps pagination from interrupting a proposal refresh", () => {
  state.matches = [{
    id: "match", status: "proposal", my_item_side: "b",
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  state.refreshing = true;
  const view = renderWithProviders(<Matches />);
  const updating = screen.getByRole("button", { name: "Atualizando propostas…" });
  expect(updating).toBeDisabled();
  fireEvent.click(updating);
  expect(state.next).not.toHaveBeenCalled();

  state.refreshing = false;
  state.nextError = true;
  view.rerender(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
  expect(state.next).toHaveBeenCalledWith({ cancelRefetch: false });
});

it("keeps a proposal link available for a retry after a temporary failure", () => {
  state.focused = { isFetched: true, isError: true, refetch: state.retryFocused };
  const view = renderWithProviders(<Matches />, { route: "/partidas?proposta=30308fc5-e1b5-4e5c-8539-f69c18071e0b" });
  fireEvent.click(screen.getByRole("button", { name: "Tentar abrir a proposta novamente" }));
  expect(state.retryFocused).toHaveBeenCalledOnce();

  state.focused = { isFetched: true, isFetching: true };
  view.rerender(<Matches />);

  state.focused = { isFetched: true, isSuccess: true, data: {
    id: "match", status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Proposta recuperada", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  } };
  view.rerender(<Matches />);
  expect(screen.getByRole("heading", { name: "Proposta recuperada" })).toBeInTheDocument();
});

it("locks the competing decision and opens the accepted proposal before refreshing the list", async () => {
  let accept!: (status: "accepted") => void;
  state.accept.mockReturnValueOnce(new Promise<"accepted">(resolve => { accept = resolve; }));
  state.matches = [{
    id: "match", status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Proposta pendente", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  function Route() {
    return <output>{useLocation().pathname}</output>;
  }
  const view = renderWithProviders(<><Matches /><Route /></>, { route: "/partidas" });
  const invalidate = vi.spyOn(view.queryClient, "invalidateQueries").mockReturnValue(new Promise(() => {}));
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Proposta pendente/ }));
  fireEvent.click(screen.getByRole("button", { name: "Negociar Proposta" }));
  const reject = screen.getByRole("button", { name: "Recusar" });
  const locked = reject.hasAttribute("disabled");
  fireEvent.click(reject);
  await act(async () => accept("accepted"));

  expect(locked).toBe(true);
  expect(state.reject).not.toHaveBeenCalled();
  expect(state.accept).toHaveBeenCalledOnce();
  expect(invalidate).toHaveBeenCalled();
  await waitFor(() => expect(screen.getByText("/match/match")).toBeInTheDocument());
});

it("keeps a newly opened proposal visible when the previous decision returns", async () => {
  let accept!: (status: "accepted") => void;
  state.accept.mockReturnValueOnce(new Promise<"accepted">(resolve => { accept = resolve; }));
  state.matches = ["Primeira proposta", "Segunda proposta"].map((name, index) => ({
    id: String(index), status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item-" + index, name, market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }));
  function Route() {
    return <output>{useLocation().pathname}</output>;
  }
  renderWithProviders(<><Matches /><Route /></>, { route: "/partidas" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Primeira proposta/ }));
  fireEvent.click(screen.getByRole("button", { name: "Negociar Proposta" }));
  fireEvent.click(screen.getByRole("button", { name: "Voltar às propostas" }));
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Segunda proposta/ }));
  await act(async () => accept("accepted"));

  expect(screen.getByRole("heading", { name: "Segunda proposta", level: 2 })).toBeInTheDocument();
  expect(screen.getByText("/partidas")).toBeInTheDocument();
  expect(screen.queryByText("/match/0")).not.toBeInTheDocument();
});

it("caches the completed outcome after recovering a lost acceptance", async () => {
  state.accept.mockResolvedValueOnce("completed");
  state.matches = [{
    id: "match", status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Proposta concluída", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  const view = renderWithProviders(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Proposta concluída/ }));
  fireEvent.click(screen.getByRole("button", { name: "Negociar Proposta" }));

  await waitFor(() => expect(view.queryClient.getQueryData(["match", "match", "me"])).toMatchObject({
    status: "completed", confirmed_by_a: true, confirmed_by_b: true,
  }));
});

it("acknowledges delivery while refreshing the selected trade in the background", async () => {
  const match = {
    id: "match", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  };
  state.matches = [match];
  state.confirm.mockResolvedValueOnce(undefined);
  let refresh!: (value: unknown) => void;
  state.detail.mockReturnValueOnce(new Promise(resolve => { refresh = resolve; }));

  renderWithProviders(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar conclusão" }));
  expect(await screen.findByText("Sua confirmação foi registrada")).toBeInTheDocument();
  expect(state.confirm).toHaveBeenCalledExactlyOnceWith("match", "me");
  expect(state.detail).toHaveBeenCalledExactlyOnceWith("match", "me");

  await act(async () => refresh({ ...match, status: "completed", confirmed_by_a: true, confirmed_by_b: true }));
  expect(screen.getByText("Negociação concluída ✅")).toBeInTheDocument();
});

it("lets the user confirm a second trade while the first confirmation is pending", async () => {
  let finishFirst!: () => void;
  state.confirm.mockReturnValueOnce(new Promise<void>(resolve => { finishFirst = resolve; })).mockResolvedValueOnce(undefined);
  state.detail.mockResolvedValueOnce(null);
  state.matches = ["Primeira entrega", "Segunda entrega"].map((name, index) => ({
    id: String(index), status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item-" + index, name, market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }));

  renderWithProviders(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Primeira entrega/ }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar conclusão" }));
  fireEvent.click(screen.getByRole("button", { name: "Voltar às propostas" }));
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Segunda entrega/ }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar conclusão" }));

  expect(await screen.findByText("Sua confirmação foi registrada")).toBeInTheDocument();
  expect(state.confirm.mock.calls).toEqual([["0", "me"], ["1", "me"]]);
  await act(async () => finishFirst());
  expect(screen.getByRole("heading", { name: "Segunda entrega", level: 2 })).toBeInTheDocument();
});

it("locks competing actions on a cancelling trade and lets the user cancel a different trade", async () => {
  let finishFirst!: () => void;
  state.cancel.mockReturnValueOnce(new Promise<void>(resolve => { finishFirst = resolve; })).mockResolvedValueOnce(undefined);
  state.matches = ["Primeira negociação", "Segunda negociação"].map((name, index) => ({
    id: String(index), status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item-" + index, name, market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }));

  renderWithProviders(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Primeira negociação/ }));
  fireEvent.click(screen.getByRole("button", { name: "Desistir da negociação" }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar desistência" }));
  expect(screen.getByRole("button", { name: "Confirmar conclusão" })).toBeDisabled();

  fireEvent.click(screen.getByRole("button", { name: "Voltar às propostas" }));
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Segunda negociação/ }));
  fireEvent.click(screen.getByRole("button", { name: "Desistir da negociação" }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar desistência" }));
  await waitFor(() => expect(state.cancel.mock.calls).toEqual([["0", "me"], ["1", "me"]]));
  await act(async () => finishFirst());
});

it("keeps the trade open and removes obsolete actions after the other participant cancels", async () => {
  const match = {
    id: "match", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  };
  state.matches = [match];
  const view = renderWithProviders(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
  fireEvent.click(screen.getByRole("button", { name: "Desistir da negociação" }));
  expect(screen.getByRole("alertdialog")).toBeInTheDocument();

  state.live = { data: { ...match, status: "cancelled", cancellation_reason: "withdrawn_before_delivery" } };
  view.rerender(<Matches />);
  await waitFor(() => expect(screen.queryByRole("alertdialog")).not.toBeInTheDocument());
  expect(screen.getByRole("heading", { name: "Câmera QA", level: 2 })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Confirmar conclusão" })).not.toBeInTheDocument();
});

it("preserves a remote cancellation when an older delivery acknowledgement arrives", async () => {
  const match = {
    id: "match", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  };
  state.matches = [match];
  let acknowledge!: () => void;
  state.confirm.mockReturnValueOnce(new Promise<void>(resolve => { acknowledge = resolve; }));
  state.detail.mockReturnValueOnce(new Promise(() => {}));

  const view = renderWithProviders(<Matches />);
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar conclusão" }));
  state.live = { data: { ...match, status: "cancelled", cancellation_reason: "withdrawn_before_delivery" } };
  view.rerender(<Matches />);
  const notice = "Negociação cancelada antes da entrega";
  expect(await screen.findByText(notice)).toBeInTheDocument();

  await act(async () => acknowledge());
  expect(screen.getByText(notice)).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Desistir da negociação" })).not.toBeInTheDocument();
});

it("allows deciding a second proposal while the first acceptance is pending", async () => {
  let accept!: (status: "accepted") => void;
  state.accept.mockReturnValueOnce(new Promise<"accepted">(resolve => { accept = resolve; }));
  state.reject.mockResolvedValueOnce(undefined);
  state.matches = ["Primeira oferta", "Segunda oferta"].map((name, index) => ({
    id: String(index), status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item-" + index, name, market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }));
  renderWithProviders(<Matches />, { route: "/partidas" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Primeira oferta/ }));
  fireEvent.click(screen.getByRole("button", { name: "Negociar Proposta" }));
  expect(screen.getByRole("button", { name: "Recusar" })).toBeDisabled();
  fireEvent.click(screen.getByRole("button", { name: "Voltar às propostas" }));
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Segunda oferta/ }));
  fireEvent.click(screen.getByRole("button", { name: "Recusar" }));
  await waitFor(() => expect(state.reject).toHaveBeenCalledExactlyOnceWith("1"));
  await act(async () => accept("accepted"));
  expect(screen.queryByRole("heading", { name: "Primeira oferta", level: 2 })).not.toBeInTheDocument();
});

it("keeps a newer cancellation when an older acceptance response arrives", async () => {
  const proposal = {
    id: "match", status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  };
  state.matches = [proposal];
  let accept!: (status: "accepted") => void;
  state.accept.mockReturnValueOnce(new Promise<"accepted">(resolve => { accept = resolve; }));
  function Route() { return <output>{useLocation().pathname}</output>; }
  const view = renderWithProviders(<><Matches /><Route /></>, { route: "/partidas" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
  fireEvent.click(screen.getByRole("button", { name: "Negociar Proposta" }));

  const cancelled = { ...proposal, status: "cancelled", cancellation_reason: "withdrawn_before_delivery" };
  state.live = { data: cancelled };
  view.queryClient.setQueryDefaults(["match", "match", "me"], { gcTime: Infinity });
  view.queryClient.setQueryData(["match", "match", "me"], cancelled);
  view.rerender(<><Matches /><Route /></>);
  expect(await screen.findByText("Negociação cancelada antes da entrega")).toBeInTheDocument();

  await act(async () => accept("accepted"));
  expect(view.queryClient.getQueryData(["match", "match", "me"])).toMatchObject({ status: "cancelled" });
  expect(screen.getByText("/partidas")).toBeInTheDocument();
  expect(screen.getByText("Negociação cancelada antes da entrega")).toBeInTheDocument();
});

it("refreshes the selected negotiation and inbox when confirming a remotely cancelled trade fails", async () => {
  state.matches = [{
    id: "match", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  state.confirm.mockRejectedValueOnce(new Error("Esta troca não pode ser confirmada"));
  const { queryClient } = renderWithProviders(<Matches />);
  const refresh = vi.spyOn(queryClient, "invalidateQueries");

  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
  fireEvent.click(screen.getByRole("button", { name: "Confirmar conclusão" }));

  await waitFor(() => expect(refresh).toHaveBeenCalledWith({ queryKey: ["match", "match"] }));
  expect(refresh).toHaveBeenCalledWith({ queryKey: ["matches"] });
});

it("does not reopen the rating after a manual open and skip before the automatic prompt", async () => {
  vi.useFakeTimers();
  try {
    state.matches = [{
      id: "match", status: "completed", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
      item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
      other_user: { user_id: "other", display_name: "Ana QA" },
    }];
    renderWithProviders(<Matches />);
    fireEvent.click(screen.getByRole("button", { name: /Concluídas/ }));
    fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
    fireEvent.click(screen.getByRole("button", { name: "Avaliar negociação" }));
    fireEvent.click(screen.getByRole("button", { name: "Pular avaliação" }));

    await act(async () => { await vi.advanceTimersByTimeAsync(650); });
    expect(screen.queryByRole("button", { name: "Pular avaliação" })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Avaliar negociação" }));
    expect(screen.getByRole("button", { name: "Pular avaliação" })).toBeInTheDocument();
  } finally {
    vi.useRealTimers();
  }
});

it("exposes the retry for a new proposal link when another proposal was open", async () => {
  state.matches = [{
    id: "old", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Proposta anterior", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  function IncomingLink() {
    const navigate = useNavigate();
    return <button onClick={() => navigate("/partidas?proposta=30308fc5-e1b5-4e5c-8539-f69c18071e0b")}>Abrir link recebido</button>;
  }

  renderWithProviders(<><Matches /><IncomingLink /></>, { route: "/partidas" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Proposta anterior/ }));
  expect(screen.getByRole("heading", { name: "Proposta anterior", level: 2 })).toBeInTheDocument();

  state.focused = { isError: true, refetch: state.retryFocused };
  fireEvent.click(screen.getByRole("button", { name: "Abrir link recebido" }));

  expect(await screen.findByRole("navigation", { name: "Navegação principal" })).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Tentar abrir a proposta novamente" }));
  expect(state.retryFocused).toHaveBeenCalledOnce();
});

it("keeps a manually selected proposal when an earlier link finishes loading", async () => {
  const proposal = (id: string, name: string) => ({
    id, status: "proposal", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item-" + id, name, market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  });
  state.matches = [proposal("manual", "Escolhida na lista")];
  state.focused = { isFetching: true };
  const view = renderWithProviders(<Matches />, { route: "/partidas?proposta=30308fc5-e1b5-4e5c-8539-f69c18071e0b" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Escolhida na lista/ }));
  expect(screen.getByRole("heading", { name: "Escolhida na lista", level: 2 })).toBeInTheDocument();

  state.focused = { isSuccess: true, data: proposal("linked", "Link anterior") };
  view.rerender(<Matches />);

  expect(screen.getByRole("heading", { name: "Escolhida na lista", level: 2 })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Link anterior", level: 2 })).not.toBeInTheDocument();
});

it("keeps the open negotiation's dialog when its notification is repeated", async () => {
  const id = "30308fc5-e1b5-4e5c-8539-f69c18071e0b";
  state.matches = [{
    id, status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Proposta aberta", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  state.focused = { isSuccess: true, data: state.matches[0] };
  function IncomingLink() {
    const navigate = useNavigate();
    return <button onClick={() => navigate("/partidas?proposta=" + id.toUpperCase())}>Notificação repetida</button>;
  }
  renderWithProviders(<><Matches /><IncomingLink /></>, { route: "/partidas" });
  const repeat = screen.getByRole("button", { name: "Notificação repetida" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Proposta aberta/ }));
  fireEvent.click(screen.getByRole("button", { name: "Desistir da negociação" }));
  expect(screen.getByRole("alertdialog", { name: "Desistir desta negociação?" })).toBeVisible();

  fireEvent.click(repeat);
  expect(screen.getByRole("alertdialog", { name: "Desistir desta negociação?" })).toBeVisible();
});

it.each(["", "link-invalido"])("lets users dismiss a malformed proposal link (%s)", (id) => {
  function CurrentSearch() {
    return <output aria-label="Endereço atual">{useLocation().search}</output>;
  }
  renderWithProviders(<><Matches /><CurrentSearch /></>, { route: `/partidas?proposta=${id}&origem=qa` });
  expect(screen.getByText("Este link de proposta é inválido.")).toBeVisible();
  expect(screen.queryByRole("button", { name: "Tentar abrir a proposta novamente" })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Dispensar" }));
  expect(screen.queryByText("Este link de proposta é inválido.")).not.toBeInTheDocument();
  expect(screen.getByLabelText("Endereço atual")).toHaveTextContent("?origem=qa");
});

it("preserves the selected trade and retries its chat if no conversation was found", async () => {
  findChat.mockResolvedValueOnce(null).mockResolvedValueOnce("chat-qa");
  state.matches = [{
    id: "match", status: "accepted", my_item_side: "b", item_a: null, cash_amount_cents: 15000,
    item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
    other_user: { user_id: "other", display_name: "Ana QA" },
  }];
  function CurrentPath() {
    return <output aria-label="Endereço atual">{useLocation().pathname}</output>;
  }
  renderWithProviders(<><Matches /><CurrentPath /></>, { route: "/partidas" });
  fireEvent.click(screen.getByRole("button", { name: /Abrir proposta: Câmera QA/ }));
  await act(async () => { fireEvent.click(screen.getByRole("button", { name: "Chat" })); });
  expect(screen.getByLabelText("Endereço atual")).toHaveTextContent("/partidas");
  expect(screen.getByRole("heading", { name: "Câmera QA", level: 2 })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Chat" })).toBeEnabled();

  fireEvent.click(screen.getByRole("button", { name: "Chat" }));
  await waitFor(() => expect(screen.getByLabelText("Endereço atual")).toHaveTextContent("/chat/chat-qa"));
});
