import { act, fireEvent, screen } from "@testing-library/react";
import { Route, Routes } from "react-router-dom";
import { expect, it, vi } from "vitest";
import Match from "@/pages/Match";
import { renderWithProviders } from "./helpers/renderWithProviders";

const { findChat, watchMatch } = vi.hoisted(() => ({ findChat: vi.fn(), watchMatch: vi.fn() }));
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "viewer" } }) }));
vi.mock("@/hooks/useRatings", () => ({ useMatchRating: () => ({}) }));
vi.mock("@/hooks/useMatches", () => ({
  useMatch: (...args: unknown[]) => {
    watchMatch(...args);
    return {
      data: {
        id: "trade", status: "accepted", my_item_side: "b", item_a: null,
        item_b: { id: "item", name: "Câmera QA", market_value: 15000, item_images: [] },
        other_user: { user_id: "other", display_name: "Ana QA" },
      },
    };
  },
}));
vi.mock("@/services/messageService", () => ({ getConversationIdForMatch: findChat }));

it("does not open a late conversation after the user returns to Trocas", async () => {
  const canvas = vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
  let reply!: (id: string) => void;
  findChat.mockReturnValueOnce(new Promise<string>(resolve => { reply = resolve; }));
  try {
    renderWithProviders(<Routes>
      <Route path="/match/:matchId" element={<Match />} />
      <Route path="/partidas" element={<h1>Trocas</h1>} />
      <Route path="/chat/:conversationId" element={<h1>Conversa aberta</h1>} />
    </Routes>, { route: "/match/trade" });
    expect(watchMatch).toHaveBeenCalledWith("trade", true);
    fireEvent.click(screen.getByRole("button", { name: "Iniciar conversa" }));
    fireEvent.click(screen.getByRole("button", { name: "Voltar para Trocas" }));
    expect(screen.getByRole("heading", { name: "Trocas" })).toBeInTheDocument();
    expect(findChat.mock.calls[0][1].aborted).toBe(true);
    await act(async () => reply("chat"));
    expect(screen.getByRole("heading", { name: "Trocas" })).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Conversa aberta" })).not.toBeInTheDocument();
  } finally {
    canvas.mockRestore();
  }
});
