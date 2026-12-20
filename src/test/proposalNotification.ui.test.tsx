import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";
import Match from "@/pages/Match";

const state = vi.hoisted(() => ({
  status: "proposal",
  conversation: vi.fn(),
}));
vi.mock("@/hooks/useMatches", () => ({
  useMatch: () => ({
    data: {
      id: "trade",
      status: state.status,
      my_item_side: "b",
      item_a: null,
      item_b: { name: "Monitor" },
      other_user: { user_id: "other", display_name: "Ana" },
    },
  }),
}));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "me" } }) }));
vi.mock("@/hooks/useRatings", () => ({ useMatchRating: () => ({ data: null }) }));
vi.mock("@/components/RatingDialog", () => ({ default: () => null }));
vi.mock("@/services/messageService", () => ({
  getConversationIdForMatch: state.conversation,
}));

function Destination() {
  const { pathname, search } = useLocation();
  return <p>{pathname}{search}</p>;
}

function openMatch() {
  render(
    <MemoryRouter initialEntries={["/match/trade"]}>
      <Routes>
        <Route path="/match/:matchId" element={<Match />} />
        <Route path="/partidas" element={<Destination />} />
        <Route path="/chat/:conversationId" element={<Destination />} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  state.status = "proposal";
  state.conversation.mockReset();
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
});

it("opens the offer details from an old pending proposal link without querying chat", async () => {
  openMatch();
  expect(await screen.findByText("/partidas?proposta=trade")).toBeVisible();
  expect(state.conversation).not.toHaveBeenCalled();
});

it("opens chat on explicit retry after the accepted proposal's conversation becomes available", async () => {
  state.status = "accepted";
  state.conversation.mockResolvedValueOnce(null).mockResolvedValueOnce("conversation");
  openMatch();
  expect(state.conversation).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole("button", { name: "Iniciar conversa" }));
  expect(await screen.findByRole("alert")).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "Iniciar conversa" }));
  expect(await screen.findByText("/chat/conversation")).toBeVisible();
});

it("opens the completed trade details from a match link", async () => {
  state.status = "completed";
  openMatch();
  expect(await screen.findByText("/partidas?proposta=trade")).toBeVisible();
  expect(screen.queryByRole("button", { name: "Iniciar conversa" })).not.toBeInTheDocument();
  expect(state.conversation).not.toHaveBeenCalled();
});
