import { afterEach, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import { getMessages, markConversationHypeOpened, markMessagesAsRead } from "@/services/messageService";
import { isConversationBlocked } from "@/services/reportService";
vi.mock("@/integrations/supabase/client", async () => ({ supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });
it.each(["messages", "access"])("bounds a stalled %s read to eight seconds and propagates failure", async kind => {
  vi.useFakeTimers();
  const timeout = vi.spyOn(AbortSignal, "timeout").mockImplementation(ms => {
    const controller = new AbortController(); setTimeout(() => controller.abort(), ms); return controller.signal;
  });
  const query = makeQueryBuilder(); let signal: AbortSignal | undefined;
  query.abortSignal.mockImplementation((value: AbortSignal) => { signal = value; return query; });
  query.then = (resolve: (value: unknown) => unknown) => new Promise(done => {
    signal?.addEventListener("abort", () => done({ data: null, error: new Error("read_timeout") }));
  }).then(resolve);
  mockSupabaseClient.from.mockReturnValue(query); mockSupabaseClient.rpc.mockReturnValue(query);
  const pending = kind === "messages" ? getMessages("chat") : isConversationBlocked("chat");
  const result = pending.catch(error => error);
  expect(timeout).toHaveBeenCalledWith(8000);
  await vi.advanceTimersByTimeAsync(8000); expect(await result).toMatchObject({ message: "read_timeout" });
});

const readWrite = (status: number, error: Error | null = null) => {
  const query = makeQueryBuilder();
  query.is = vi.fn(() => query);
  query.then = (resolve: (value: unknown) => unknown) => Promise.resolve({ status, error }).then(resolve);
  return query;
};

it("bounds and retries a transient read-receipt write once", async () => {
  const first = readWrite(0, new Error("Transport expired"));
  const second = readWrite(204);
  mockSupabaseClient.from.mockReset().mockReturnValueOnce(first).mockReturnValueOnce(second);
  const timeout = vi.spyOn(AbortSignal, "timeout");

  await expect(markMessagesAsRead("chat", "viewer")).resolves.toBeUndefined();
  expect(timeout.mock.calls).toEqual([[6000], [6000]]);
  for (const query of [first, second]) {
    expect(query.eq).toHaveBeenCalledWith("conversation_id", "chat");
    expect(query.neq).toHaveBeenCalledWith("sender_id", "viewer");
    expect(query.is).toHaveBeenCalledWith("read_at", null);
  }
  expect(mockSupabaseClient.from).toHaveBeenCalledTimes(2);
});

it("does not retry a read receipt once the conversation scope aborts", async () => {
  const scope = new AbortController();
  const query = readWrite(0, new Error("Transport expired"));
  query.then = (resolve: (value: unknown) => unknown) => {
    scope.abort();
    return Promise.resolve({ status: 0, error: new Error("Scope ended") }).then(resolve);
  };
  mockSupabaseClient.from.mockReset().mockReturnValue(query);
  await expect(markMessagesAsRead("chat", "viewer", scope.signal)).rejects.toMatchObject({ name: "AbortError" });
  expect(mockSupabaseClient.from).toHaveBeenCalledOnce();
});

it("retries an unconfirmed hype opening without replacing the first opening", async () => {
  const first = readWrite(0, new Error("Transport expired"));
  const second = readWrite(201);
  mockSupabaseClient.from.mockReset().mockReturnValueOnce(first).mockReturnValueOnce(second);
  const timeout = vi.spyOn(AbortSignal, "timeout");

  await expect(markConversationHypeOpened("chat", "viewer")).resolves.toBeUndefined();
  expect(timeout.mock.calls).toEqual([[6000], [6000]]);
  expect(first.upsert).toHaveBeenCalledWith(
    { conversation_id: "chat", user_id: "viewer" },
    { onConflict: "conversation_id,user_id", ignoreDuplicates: true },
  );
  expect(second.upsert.mock.calls).toEqual(first.upsert.mock.calls);
  expect(mockSupabaseClient.from).toHaveBeenCalledTimes(2);
});

it("does not retry a hype opening rejected by the server", async () => {
  const accessDenied = new Error("Access denied");
  const query = readWrite(403, accessDenied);
  mockSupabaseClient.from.mockReset().mockReturnValue(query);

  await expect(markConversationHypeOpened("chat", "viewer")).rejects.toBe(accessDenied);
  expect(mockSupabaseClient.from).toHaveBeenCalledOnce();
});
