import { beforeEach, describe, expect, it, vi } from "vitest";
import { acceptProposal, cancelProposal, confirmTrade, createProposal, getProposalErrorMessage, rejectProposal } from "@/services/matchService";

const { rpc, track } = vi.hoisted(() => ({ rpc: vi.fn(), track: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { rpc } }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: track }));

beforeEach(() => { vi.resetAllMocks(); });

describe("proposal persistence", () => {
  it("explains missing server support for cash proposals", () => {
    expect(getProposalErrorMessage({ code: "PGRST202", message: "create_proposal(p_cash_amount_cents) missing" }))
      .toContain("banco do Hypou precisa ser atualizado");
  });

  it.each([null, "", undefined, false, {}])("rejects an unconfirmed proposal response: %j", async data => {
    rpc.mockResolvedValue({ data, error: null });
    await expect(createProposal("a", ["item-a"], "item-b", "b")).rejects.toThrow("Não foi possível enviar a proposta");
    expect(track).not.toHaveBeenCalled();
  });

  it("returns the persisted identifier and records success only after the RPC succeeds", async () => {
    rpc.mockResolvedValue({ data: "match-1", error: null });
    await expect(createProposal("a", [], "item-b", "b", 15000)).resolves.toEqual({ id: "match-1" });
    expect(rpc).toHaveBeenCalledWith("create_proposal", {
      p_my_item_ids: [], p_their_item_id: "item-b", p_cash_amount_cents: 15000,
    });
    expect(track).toHaveBeenCalledWith("trade_started", "a", { item_count: 0, has_cash: true, offer_kind: "cash" });
  });

  it("propagates a database rejection without recording success", async () => {
    rpc.mockResolvedValue({ data: null, error: { message: "Item alvo indisponível" } });
    await expect(createProposal("a", "item-a", "item-b", "b")).rejects.toThrow("Item alvo indisponível");
    expect(track).not.toHaveBeenCalled();
  });

  it.each([-1, 0.5, NaN, 2147483648])("rejects invalid cash before contacting the server: %s", async cash => {
    await expect(createProposal("a", ["item-a"], "item-b", "b", cash)).rejects.toThrow("Valor em dinheiro inválido");
    expect(rpc).not.toHaveBeenCalled();
  });
});

describe.each([
  ["accept_match", acceptProposal], ["reject_match", rejectProposal],
  ["cancel_match", cancelProposal], ["confirm_trade_delivery", confirmTrade],
] as const)("trade action %s", (name, action) => {
  it("propagates server errors", async () => {
    rpc.mockResolvedValue({ data: null, error: new Error("not authorized") });
    await expect(action("match-1")).rejects.toThrow("not authorized");
    expect(track).not.toHaveBeenCalled();
  });
  it("rejects a false success response", async () => {
    rpc.mockResolvedValue({ data: false, error: null });
    await expect(action("match-1")).rejects.toThrow();
    expect(track).not.toHaveBeenCalled();
  });
  it("waits for an acknowledged state change", async () => {
    rpc.mockResolvedValue({ data: true, error: null });
    await expect(action("match-1")).resolves.toBeUndefined();
    expect(rpc).toHaveBeenCalledWith(name, { p_match_id: "match-1" });
  });
});
