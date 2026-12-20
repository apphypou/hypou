import { beforeEach, expect, it, vi } from "vitest";
import { blockUser, unblockUser } from "@/services/reportService";
import { makeQueryBuilder } from "./helpers/mockSupabase";

const state = vi.hoisted(() => ({ from: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { from: state.from } }));

const connectionError = new Error("Connection lost");
function mockBlock(status: number, error: Error | null) {
  const result = { status, error };
  state.from.mockReturnValueOnce({
    upsert: () => Object.assign(Promise.resolve(result), { abortSignal: () => Promise.resolve(result) }),
  });
}
beforeEach(() => state.from.mockReset());

it("recognizes a block that persisted despite a failed response", async () => {
  mockBlock(503, connectionError);
  const receipt = makeQueryBuilder({ blocked_id: "blocked" });
  state.from.mockReturnValueOnce(receipt);

  await expect(blockUser("blocker", "blocked")).resolves.toBeUndefined();
  expect(receipt.eq).toHaveBeenCalledWith("blocker_id", "blocker");
  expect(receipt.eq).toHaveBeenCalledWith("blocked_id", "blocked");
});

it("preserves the failure if the block was not persisted", async () => {
  mockBlock(503, connectionError);
  state.from.mockReturnValueOnce(makeQueryBuilder(null));

  await expect(blockUser("blocker", "blocked")).rejects.toBe(connectionError);
});

it("does not read a receipt after an explicit rejection", async () => {
  mockBlock(403, connectionError);
  await expect(blockUser("blocker", "blocked")).rejects.toBe(connectionError);
  expect(state.from).toHaveBeenCalledOnce();
});

it.each([
  { row: null, error: null, recovered: true },
  { row: { blocked_id: "blocked" }, error: null, recovered: false },
  { row: null, error: new Error("Read failed"), recovered: false },
])("only reconciles an unblock when the server confirms the row is absent ($recovered)", async ({ row, error, recovered }) => {
  const deletion = makeQueryBuilder(null, connectionError);
  deletion.abortSignal.mockResolvedValueOnce({ data: null, error: connectionError, status: 503 });
  const receipt = makeQueryBuilder(row, error);
  state.from.mockReturnValueOnce(deletion).mockReturnValueOnce(receipt);

  const outcome = expect(unblockUser("blocker", "blocked"));
  if (recovered) await outcome.resolves.toBeUndefined();
  else await outcome.rejects.toBe(connectionError);
  expect(receipt.eq).toHaveBeenCalledWith("blocker_id", "blocker");
  expect(receipt.eq).toHaveBeenCalledWith("blocked_id", "blocked");
});
