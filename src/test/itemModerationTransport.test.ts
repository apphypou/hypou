import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { moderateItem } from "@/services/itemService";
import { FunctionsFetchError } from "@supabase/supabase-js";

const state = vi.hoisted(() => ({ invoke: vi.fn(), deadline: vi.fn(), statusFilter: vi.fn(), read: vi.fn(), update: vi.fn(), receipt: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    rpc: () => ({ abortSignal: () => ({ maybeSingle: state.receipt }) }),
    from: () => ({
      select: () => {
        const query = { eq: () => query, abortSignal: () => query, single: state.read };
        return query;
      },
      update: () => (state.update(), {
        eq: () => {
          const query = {
            neq: (field: string, value: string) => { state.statusFilter(field, value); return query; },
            abortSignal: (signal: AbortSignal) => {
              state.deadline(signal);
              return Promise.resolve({ error: null });
            },
          };
          return query;
        },
      }),
    }),
    functions: { invoke: state.invoke },
  },
}));

afterEach(() => vi.useRealTimers());
beforeEach(() => {
  state.receipt.mockReset().mockResolvedValue({ data: null, error: { code: "PGRST202" } });
});

it("ends the wait for an unanswered queue request and allows a retry", async () => {
  vi.useFakeTimers();
  state.invoke.mockImplementationOnce((_name, { timeout }) => new Promise(resolve => {
    if (timeout) setTimeout(() => resolve({ error: new Error("Timeout") }), timeout);
  })).mockResolvedValueOnce({ data: { approved: false, queued: true, reason: "Aguardando análise" } });

  const failed = expect(moderateItem("item", true)).rejects.toThrow("Tente novamente");
  await vi.advanceTimersByTimeAsync(12_000);
  expect(state.invoke).toHaveBeenCalledWith("moderate-item", expect.objectContaining({ timeout: 12_000 }));
  await failed;
  expect(state.deadline).toHaveBeenCalledWith(expect.any(AbortSignal));
  await expect(moderateItem("item", true)).resolves.toMatchObject({ queued: true });
  expect(state.statusFilter).toHaveBeenCalledWith("status", "pending_moderation");
});

it("keeps a completed moderation result when retrying an unchanged draft", async () => {
  state.invoke.mockClear();
  state.update.mockClear();
  state.read.mockResolvedValue({ data: { status: "active" }, error: null });
  await expect(moderateItem("item", true, { ownerId: "owner", resume: true })).resolves.toMatchObject({ approved: true });
  expect(state.update).not.toHaveBeenCalled();
  expect(state.invoke).not.toHaveBeenCalled();
});

it("recognizes approval if the worker finishes just before a queue retry", async () => {
  state.invoke.mockReset().mockResolvedValueOnce({ error: { context: new Response("{}", { status: 409 }) } });
  state.update.mockClear();
  state.read.mockReset()
    .mockResolvedValueOnce({ data: { status: "pending_moderation" }, error: null })
    .mockResolvedValueOnce({ data: { status: "active" }, error: null });
  await expect(moderateItem("item", true, { ownerId: "owner", resume: true })).resolves.toMatchObject({ approved: true });
  expect(state.update).not.toHaveBeenCalled();
  expect(state.read).toHaveBeenCalledTimes(2);
});

it.each(["active", "rejected", "pending_moderation"])(
  "reconciles a lost moderation response with the owner's saved state %s",
  async status => {
    state.invoke.mockReset().mockResolvedValueOnce({ error: new FunctionsFetchError(new Error("Connection reset")) });
    state.update.mockClear();
    state.read.mockReset().mockResolvedValueOnce({
      data: { status, moderation_reason: "Resultado gravado", moderation_reason_code: "other_policy_violation" },
      error: null,
    });

    const published = moderateItem("item", true, { ownerId: "owner" });
    if (status === "pending_moderation") await expect(published).rejects.toThrow("Tente novamente");
    else await expect(published).resolves.toMatchObject({ approved: status === "active", reason: "Resultado gravado" });
    expect(state.read).toHaveBeenCalledOnce();
    expect(state.update).toHaveBeenCalledOnce();
    expect(state.invoke).toHaveBeenCalledOnce();
  },
);

it("keeps a definitive authorization failure without reading the item status", async () => {
  state.read.mockClear();
  state.invoke.mockReset().mockResolvedValueOnce({
    error: { context: new Response(JSON.stringify({ error: "Acesso negado" }), { status: 403 }) },
  });

  await expect(moderateItem("item", true, { ownerId: "owner" })).rejects.toThrow("Acesso negado");
  expect(state.read).not.toHaveBeenCalled();
  expect(state.receipt).not.toHaveBeenCalled();
});

it.each([true, false])("trusts the confirmed queue flag after losing a response (%s)", async queued => {
  state.invoke.mockReset().mockResolvedValueOnce({ error: new FunctionsFetchError(new Error("Connection reset")) });
  state.receipt.mockResolvedValueOnce({
    data: { status: "pending_moderation", queued, moderation_reason: null, moderation_reason_code: null },
    error: null,
  });
  state.read.mockClear();
  const request = moderateItem("item", true, { ownerId: "owner" });

  if (queued) await expect(request).resolves.toMatchObject({ queued: true, approved: false });
  else await expect(request).rejects.toThrow("Tente novamente");
  expect(state.receipt).toHaveBeenCalledOnce();
  expect(state.read).not.toHaveBeenCalled();
  expect(state.invoke).toHaveBeenCalledOnce();
});

it("reuses the current queue when resuming without consuming another moderation request", async () => {
  state.update.mockClear();
  state.read.mockReset().mockResolvedValueOnce({ data: { status: "pending_moderation" }, error: null });
  state.receipt.mockResolvedValueOnce({
    data: { status: "pending_moderation", queued: true, moderation_reason: null, moderation_reason_code: null },
    error: null,
  });
  state.invoke.mockReset().mockResolvedValue({
    error: { context: new Response(JSON.stringify({ error: "Aguarde para tentar novamente" }), { status: 429 }) },
  });

  await expect(moderateItem("item", true, { ownerId: "owner", resume: true }))
    .resolves.toMatchObject({ queued: true, approved: false });
  expect(state.receipt).toHaveBeenCalledOnce();
  expect(state.update).not.toHaveBeenCalled();
  expect(state.invoke).not.toHaveBeenCalled();
});
