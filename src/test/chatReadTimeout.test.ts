import { afterEach, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import { getMessages } from "@/services/messageService";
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
