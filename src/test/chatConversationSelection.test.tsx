import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { ReactNode } from "react";
import { act, fireEvent, screen } from "@testing-library/react";
import { renderWithProviders } from "./helpers/renderWithProviders";
import Chat from "@/pages/Chat";

const navigate = vi.fn();

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return { ...actual, useNavigate: () => navigate };
});

vi.mock("@/hooks/useAuth", () => ({
  useAuth: () => ({ user: { id: "me" } }),
}));

vi.mock("@/hooks/use-toast", () => ({
  useToast: () => ({ toast: vi.fn() }),
}));

vi.mock("@/components/ScreenLayout", () => ({
  default: ({ children }: { children: ReactNode }) => <main>{children}</main>,
}));

vi.mock("@/components/BottomNav", () => ({
  default: () => null,
}));

const conversation = {
  id: "conversation-1",
  unread_count: 0,
  match_status: "completed",
  last_message: {
    content: "Tudo certo",
    created_at: "2026-07-27T03:00:00.000Z",
    sender_id: "other-user",
  },
  other_user: { user_id: "other-user", display_name: "Ana", avatar_url: null },
  other_item: { name: "Bicicleta", image_url: null },
  my_item: { name: "Skate" },
};

let emptyConversations = false;
let activeConversations: Array<Omit<typeof conversation, "last_message"> & {
  last_message: typeof conversation.last_message | null;
  hype_opened_at?: string | null;
}> = [conversation];
let hasNextPage = false;
let readFailed = false;
let nextPageFailed = false;
let refreshing = false;
const refetch = vi.fn();
const fetchNextPage = vi.fn();
const restore = vi.fn();

vi.mock("@/hooks/useMessages", () => ({
  useConversations: () => ({ data: emptyConversations ? [] : activeConversations, isLoading: false, isFetching: refreshing, hasNextPage, fetchNextPage, isError: readFailed, isRefetchError: readFailed && !emptyConversations && !nextPageFailed, isFetchNextPageError: nextPageFailed, refetch }),
  useArchiveConversation: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useArchiveConversations: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useUnarchiveConversation: () => ({ mutateAsync: restore, isPending: false }),
}));

describe("Chat conversation selection", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    navigate.mockReset();
    emptyConversations = false;
    activeConversations = [conversation];
    hasNextPage = false;
    readFailed = false;
    nextPageFailed = false;
    refreshing = false;
    refetch.mockClear();
    fetchNextPage.mockClear();
    restore.mockClear();
  });

  afterEach(() => vi.useRealTimers());

  it("keeps archive navigation in the header and exploration in the empty state", () => {
    emptyConversations = true;
    renderWithProviders(<Chat />);

    expect(screen.queryByRole("button", { name: "Ver arquivadas" })).not.toBeInTheDocument();
    const archived = screen.getByRole("button", { name: "Arquivadas" });
    expect(archived.closest("header")).not.toBeNull();
    fireEvent.click(archived);
    expect(screen.getByText("Nenhuma conversa arquivada")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Mensagens" }));
    fireEvent.click(screen.getByRole("button", { name: "Explorar itens" }));
    expect(navigate).toHaveBeenCalledWith("/explorar");
  });

  it("loads the next page from the same scroll area as the conversations", () => {
    hasNextPage = true;
    renderWithProviders(<Chat />);

    const conversation = screen.getByRole("button", { name: /Abrir conversa com Ana/i });
    const loadMore = screen.getByRole("button", { name: "Carregar mais conversas" });
    const scrollArea = conversation.closest(".overflow-y-auto");
    expect(scrollArea).not.toBeNull();
    expect(loadMore.closest(".overflow-y-auto")).toBe(scrollArea);
    fireEvent.click(loadMore);
    expect(fetchNextPage).toHaveBeenCalledTimes(1);
  });

  it("keeps pagination from interrupting a conversation refresh", () => {
    hasNextPage = true;
    refreshing = true;
    const view = renderWithProviders(<Chat />);

    const updating = screen.getByRole("button", { name: "Atualizando conversas…" });
    expect(updating).toBeDisabled();
    fireEvent.click(updating);
    expect(fetchNextPage).not.toHaveBeenCalled();

    refreshing = false;
    view.rerender(<Chat />);
    fireEvent.click(screen.getByRole("button", { name: "Carregar mais conversas" }));
    expect(fetchNextPage).toHaveBeenCalledWith({ cancelRefetch: false });
  });

  it("offers a retry instead of an empty-state message if the first page fails", () => {
    emptyConversations = true;
    readFailed = true;
    renderWithProviders(<Chat />);

    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar suas conversas.");
    expect(screen.queryByText("Comece uma conversa por uma troca")).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(refetch).toHaveBeenCalledTimes(1);
  });

  it("keeps loaded conversations visible and offers retry after a refresh fails", () => {
    readFailed = true;
    renderWithProviders(<Chat />);

    expect(screen.getByRole("button", { name: /Abrir conversa com Ana/i })).toBeInTheDocument();
    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível atualizar suas conversas.");
    fireEvent.click(screen.getByRole("button", { name: "Tentar novamente" }));
    expect(refetch).toHaveBeenCalledTimes(1);
    expect(fetchNextPage).not.toHaveBeenCalled();
  });

  it("keeps loaded conversations available when the next page fails", () => {
    readFailed = true;
    nextPageFailed = true;
    hasNextPage = true;
    renderWithProviders(<Chat />);

    expect(screen.getByRole("button", { name: /Abrir conversa com Ana/i })).toBeInTheDocument();
    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar mais conversas.");
    fireEvent.click(screen.getByRole("button", { name: "Tentar carregar mais conversas novamente" }));
    expect(fetchNextPage).toHaveBeenCalledTimes(1);
    expect(refetch).not.toHaveBeenCalled();
  });

  it("opens a conversation with a short press", () => {
    renderWithProviders(<Chat />);

    fireEvent.click(screen.getByRole("button", { name: /Abrir conversa com Ana/i }));

    expect(navigate).toHaveBeenCalledWith("/chat/conversation-1");
  });

  it("keeps an accepted hype in the conversation list after opening it without a message", () => {
    const newHype = { ...conversation, match_status: "accepted", last_message: null, hype_opened_at: null };
    activeConversations = [newHype];
    const view = renderWithProviders(<Chat />);
    expect(screen.getByRole("heading", { name: "Novos hypes" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Abrir conversa com Ana/i })).not.toBeInTheDocument();

    activeConversations = [{ ...newHype, hype_opened_at: "2026-07-27T03:02:00.000Z" }];
    view.rerender(<Chat />);
    expect(screen.queryByRole("heading", { name: "Novos hypes" })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: /Abrir conversa com Ana/i }));
    expect(navigate).toHaveBeenCalledWith("/chat/conversation-1");
  });

  it("keeps the item name in the row details rather than in the missing photo thumbnail", () => {
    renderWithProviders(<Chat />);

    const profile = screen.getByRole("button", { name: "Ver perfil de Ana" });
    expect(profile).not.toHaveTextContent("Bicicleta");
    expect(screen.getByRole("button", { name: /Abrir conversa com Ana/i })).toHaveTextContent("Skate ↔ Bicicleta");
  });

  it.each(["Enter", " "])("keeps keyboard restore (%s) independent of opening the archived conversation", async (key) => {
    renderWithProviders(<Chat />);
    fireEvent.click(screen.getByRole("button", { name: "Arquivadas" }));

    const restoreAction = screen.getByRole("button", { name: "Desarquivar conversa" });
    fireEvent.keyDown(restoreAction, { key });
    expect(navigate).not.toHaveBeenCalled();
    const open = screen.getByRole("button", { name: /Abrir conversa com Ana/i });
    const profile = screen.getByRole("button", { name: "Ver perfil de Ana" });
    expect(open).not.toContainElement(restoreAction);
    expect(open).not.toContainElement(profile);

    await act(async () => { fireEvent.click(restoreAction); });
    expect(restore).toHaveBeenCalledWith("conversation-1");
    expect(navigate).not.toHaveBeenCalled();
  });

  it("starts multi-selection after a long press without opening the conversation", () => {
    renderWithProviders(<Chat />);
    const card = screen.getByRole("button", { name: /Abrir conversa com Ana/i });

    fireEvent.pointerDown(card, { pointerType: "touch" });
    act(() => vi.advanceTimersByTime(450));
    fireEvent.pointerUp(card, { pointerType: "touch" });
    fireEvent.click(card);

    expect(navigate).not.toHaveBeenCalled();
    expect(screen.getByRole("button", { name: /Arquivar \(1\)/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Cancelar" })).toBeInTheDocument();
  });
});
