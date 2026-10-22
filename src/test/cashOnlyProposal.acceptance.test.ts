import { beforeEach, describe, expect, it, vi } from "vitest";
import { mockSupabaseClient } from "./helpers/mockSupabase";

vi.mock("@/integrations/supabase/client", () => ({ supabase: mockSupabaseClient }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));

import { createProposal } from "@/services/matchService";

describe("cash-only proposals", () => {
  beforeEach(() => vi.clearAllMocks());

  it("sends an empty item list with a positive cash offer", async () => {
    mockSupabaseClient.rpc.mockResolvedValueOnce({ data: "proposal-id", error: null });

    await expect(createProposal("buyer", [], "seller-item", "seller", 5000)).resolves.toEqual({ id: "proposal-id" });
    expect(mockSupabaseClient.rpc).toHaveBeenCalledWith("create_proposal", {
      p_my_item_ids: [],
      p_their_item_id: "seller-item",
      p_cash_amount_cents: 5000,
    });
  });

  it("rejects an offer with neither items nor positive cash before the RPC", async () => {
    await expect(createProposal("buyer", [], "seller-item", "seller", 0)).rejects.toThrow();
    await expect(createProposal("buyer", [], "seller-item", "seller", -1)).rejects.toThrow();
    expect(mockSupabaseClient.rpc).not.toHaveBeenCalled();
  });
});
