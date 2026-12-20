import { beforeEach, expect, it, vi } from "vitest";
import { makeQueryBuilder } from "./helpers/mockSupabase";
import { deleteMessage } from "@/services/messageService";

const state = vi.hoisted(() => ({ rpc: vi.fn(), from: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: state }));

const transportError = new Error("Connection lost");

beforeEach(() => {
  vi.resetAllMocks();
  state.rpc.mockReturnValue(Object.assign(
    Promise.resolve({ status: 503, error: transportError }),
    { abortSignal: vi.fn().mockResolvedValue({ status: 503, error: transportError }) },
  ));
});

it("recognizes a committed deletion after the response is lost", async () => {
  const receipt = makeQueryBuilder({ id: "message" });
  state.from.mockReturnValue(receipt);

  await expect(deleteMessage("message", "sender")).resolves.toBeUndefined();

  expect(state.rpc).toHaveBeenCalledTimes(1);
  expect(state.from).toHaveBeenCalledWith("messages");
  expect(receipt.eq).toHaveBeenCalledWith("id", "message");
  expect(receipt.eq).toHaveBeenCalledWith("sender_id", "sender");
  expect(receipt.eq).toHaveBeenCalledWith("deleted_by", "sender");
});

it("preserves the failure when the deletion cannot be confirmed", async () => {
  state.from.mockReturnValue(makeQueryBuilder(null));

  await expect(deleteMessage("message", "sender")).rejects.toBe(transportError);
});

it("does not reconcile an explicit rejection", async () => {
  const rejected = new Error("only_sender_can_delete");
  const result = { status: 400, error: rejected };
  state.rpc.mockReturnValue(Object.assign(Promise.resolve(result), {
    abortSignal: vi.fn().mockResolvedValue(result),
  }));

  await expect(deleteMessage("message", "sender")).rejects.toBe(rejected);
  expect(state.from).not.toHaveBeenCalled();
});
