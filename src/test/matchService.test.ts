import { beforeEach, describe, expect, it, vi } from "vitest";
import { acceptProposal, cancelProposal, confirmTrade, createProposal, getMatch, getProposalErrorMessage, rejectProposal } from "@/services/matchService";

const { rpc, track, from } = vi.hoisted(() => ({ rpc: vi.fn(), track: vi.fn(), from: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  rpc: (name: string, params: unknown) => {
    const response = rpc(name, params);
    return response instanceof Promise
      ? Object.assign(response, { abortSignal: () => response })
      : response;
  },
  from,
} }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: track }));

beforeEach(() => { vi.resetAllMocks(); });

it("distinguishes a failed proposal read from a missing proposal", async () => {
  const failure = new Error("connection closed");
  const read = vi.fn()
    .mockResolvedValueOnce({ data: null, error: failure })
    .mockResolvedValueOnce({ data: null, error: null });
  from.mockReturnValue({ select: () => ({ eq: () => ({ abortSignal: () => ({ single: read, maybeSingle: read }) }) }) });

  await expect(getMatch("proposal", "me")).rejects.toBe(failure);
  await expect(getMatch("proposal", "me")).resolves.toBeNull();
});

it.each([0, 503])("recovers cancellation for the current participant after status %s", async (status) => {
  const failure = new Error("connection closed");
  const read = vi.fn()
    .mockResolvedValueOnce({ data: { status: "accepted", cancelled_by: null }, error: null })
    .mockResolvedValueOnce({ data: { status: "cancelled", cancelled_by: "other" }, error: null })
    .mockResolvedValueOnce({ data: { status: "cancelled", cancelled_by: "me" }, error: null });
  from.mockReturnValue({ select: () => ({ eq: () => ({ abortSignal: () => ({ maybeSingle: read }) }) }) });
  rpc.mockResolvedValue({ data: null, error: failure, status });

  await expect(cancelProposal("match-1", "me")).rejects.toBe(failure);
  await expect(cancelProposal("match-1", "me")).rejects.toBe(failure);
  await expect(cancelProposal("match-1", "me")).resolves.toBeUndefined();
});

it.each([0, 503])("recovers confirmation for the current participant after status %s", async (status) => {
  const failure = new Error("connection closed");
  const trade = { status: "accepted", user_a_id: "a", user_b_id: "b", confirmed_by_a: true, confirmed_by_b: false };
  const read = vi.fn()
    .mockResolvedValueOnce({ data: trade, error: null })
    .mockResolvedValueOnce({ data: { ...trade, status: "completed", confirmed_by_b: true }, error: null });
  from.mockReturnValue({ select: () => ({ eq: () => ({ abortSignal: () => ({ maybeSingle: read }) }) }) });
  rpc.mockResolvedValue({ data: null, error: failure, status });

  await expect(confirmTrade("match-1", "b")).rejects.toBe(failure);
  expect(track).not.toHaveBeenCalled();
  await expect(confirmTrade("match-1", "b")).resolves.toBeUndefined();
  expect(track).not.toHaveBeenCalled();
});

it.each([
  ["accepted", acceptProposal, 0],
  ["accepted", acceptProposal, 503],
  ["rejected", rejectProposal, 0],
  ["rejected", rejectProposal, 503],
] as const)("recovers a lost receipt only if the proposal is %s", async (expected, action, status) => {
  const failure = new Error("connection closed");
  const read = vi.fn()
    .mockResolvedValueOnce({ data: { status: "proposal" }, error: null })
    .mockResolvedValueOnce({ data: { status: expected }, error: null });
  const eq = vi.fn(() => ({ abortSignal: () => ({ maybeSingle: read }) }));
  from.mockReturnValue({ select: () => ({ eq }) });
  rpc.mockResolvedValue({ data: null, error: failure, status });

  await expect(action("match-1", "user-1")).rejects.toBe(failure);
  expect(track).not.toHaveBeenCalled();
  await expect(action("match-1", "user-1")).resolves.toBe(expected === "accepted" ? "accepted" : undefined);
  expect(eq).toHaveBeenCalledWith("id", "match-1");
});

it("recovers a lost acceptance when the trade has already completed", async () => {
  const failure = new Error("gateway unavailable");
  const read = vi.fn().mockResolvedValue({ data: { status: "completed" }, error: null });
  from.mockReturnValue({ select: () => ({ eq: () => ({ abortSignal: () => ({ maybeSingle: read }) }) }) });
  rpc.mockResolvedValue({ data: null, error: failure, status: 503 });

  await expect(acceptProposal("match-1", "recipient")).resolves.toBe("completed");
  expect(track).toHaveBeenCalledWith("trade_accepted", "recipient");
});

describe("proposal persistence", () => {
  it("checks the durable receipt after the submission reaches its network deadline", async () => {
    const aborted = { data: null, error: { message: "Timeout" }, status: 0 };
    const deadline = vi.fn().mockResolvedValue(aborted);
    rpc.mockReturnValueOnce({ ...aborted, abortSignal: deadline })
      .mockReturnValueOnce({ abortSignal: async () => ({ data: "saved", error: null }) });

    await expect(createProposal("me", [], "deadline-target", "owner", 100))
      .resolves.toEqual({ id: "saved" });
    expect(deadline).toHaveBeenCalledExactlyOnceWith(expect.any(AbortSignal));
    expect(rpc.mock.calls[1][1].p_request_id).toBe(rpc.mock.calls[0][1].p_request_id);
    expect(track).toHaveBeenCalledOnce();
  });

  it("keeps the same request after both replies are lost and rotates it after recovery", async () => {
    const failure = { message: "connection closed" };
    const read = vi.fn()
      .mockResolvedValueOnce({ data: null, error: null })
      .mockResolvedValueOnce({ data: "saved", error: null })
      .mockResolvedValueOnce({ data: "new", error: null });
    rpc.mockImplementation((name) => name === "get_proposal_submission_receipt"
      ? { abortSignal: read }
      : Promise.resolve({ data: null, error: failure, status: 0 }));

    const submit = () => createProposal("me", ["offered"], "wanted", "recipient", 100, { offered: 2 });
    await expect(submit()).rejects.toThrow();
    expect(track).not.toHaveBeenCalled();
    await expect(submit()).resolves.toEqual({ id: "saved" });
    for (const i of [0, 2]) {
      expect(rpc.mock.calls[i][1].p_quantities).toEqual([2]);
      expect(rpc.mock.calls[i + 1][1].p_request_id).toBe(rpc.mock.calls[i][1].p_request_id);
    }
    expect(rpc.mock.calls[0][1].p_request_id).toBe(rpc.mock.calls[2][1].p_request_id);
    await expect(submit()).resolves.toEqual({ id: "new" });
    expect(rpc.mock.calls[4][1].p_request_id).not.toBe(rpc.mock.calls[2][1].p_request_id);
  });
  it("shares the result of simultaneous submissions of the same offer", async () => {
    let resolveRequest!: (response: { data: string; error: null }) => void;
    const response = new Promise<{ data: string; error: null }>(resolve => { resolveRequest = resolve; });
    rpc.mockReturnValueOnce(response)
      .mockResolvedValueOnce({ data: null, error: { message: "connection closed" }, status: 0 })
      .mockReturnValueOnce({ abortSignal: vi.fn().mockResolvedValue({ data: null, error: null }) });

    const first = createProposal("me", ["a", "b"], "concurrent-target", "recipient");
    const second = createProposal("me", ["b", "a"], "concurrent-target", "recipient");
    resolveRequest({ data: "match", error: null });

    expect(await Promise.allSettled([first, second])).toEqual([
      { status: "fulfilled", value: { id: "match" } },
      { status: "fulfilled", value: { id: "match" } },
    ]);
    expect(rpc).toHaveBeenCalledTimes(1);
    expect(track).toHaveBeenCalledTimes(1);
  });

  it("recovers a reordered selection but assigns a new request when quantities change", async () => {
    const read = vi.fn().mockResolvedValue({ data: null, error: null });
    rpc.mockImplementation(name => name === "get_proposal_submission_receipt"
      ? { abortSignal: read }
      : Promise.resolve({ data: null, error: { message: "connection closed" }, status: 0 }));

    await expect(createProposal("me", ["b", "a"], "target", "recipient", 0, { b: 2 })).rejects.toThrow();
    await expect(createProposal("me", ["a", "b"], "target", "recipient", 0, { b: 2 })).rejects.toThrow();
    await expect(createProposal("me", ["a", "b"], "target", "recipient", 0, { b: 3 })).rejects.toThrow();

    const [first, retry, changed] = rpc.mock.calls
      .filter(([name]) => name === "create_proposal_with_receipt")
      .map(([, payload]) => payload);
    expect(first.p_my_item_ids).toEqual(["b", "a"]);
    expect(first.p_quantities).toEqual([2, 1]);
    expect(retry.p_quantities).toEqual([1, 2]);
    expect(retry.p_request_id).toBe(first.p_request_id);
    expect(changed.p_request_id).not.toBe(first.p_request_id);
  });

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
    expect(rpc).toHaveBeenCalledWith("create_proposal_with_receipt", {
      p_request_id: expect.any(String), p_quantities: [],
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
    await expect(action("match-1")).resolves.toBe(name === "accept_match" ? "accepted" : undefined);
    expect(rpc).toHaveBeenCalledWith(name, { p_match_id: "match-1" });
  });
});

it.each([
  ["accept_match", acceptProposal],
  ["reject_match", rejectProposal],
  ["cancel_match", cancelProposal],
  ["confirm_trade_delivery", confirmTrade],
] as const)("applies a deadline to %s", async (name, action) => {
  const error = new Error("not authorized");
  const abortSignal = vi.fn().mockResolvedValue({ data: null, error, status: 403 });
  rpc.mockReturnValueOnce({ error, status: 403, abortSignal });

  await expect(action("trade", "viewer")).rejects.toBe(error);
  expect(rpc).toHaveBeenCalledExactlyOnceWith(name, { p_match_id: "trade" });
  expect(abortSignal).toHaveBeenCalledExactlyOnceWith(expect.any(AbortSignal));
  expect(from).not.toHaveBeenCalled();
});
