// @vitest-environment node
import { afterEach, expect, it, vi } from "vitest";
import { getConversationIdForMatch, getConversations, sendMessage } from "@/services/messageService";

const state = vi.hoisted(() => ({ fetch: vi.fn() }));
vi.mock("@/integrations/supabase/client", async () => {
  const { createClient } = await import("@supabase/supabase-js");
  return { supabase: createClient("http://127.0.0.1:55531", "qa-only-public-key", {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { fetch: (...args) => state.fetch(...args) },
  }) };
});
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });

it.each([
  ["send", () => sendMessage("qa-conversation", "qa-user", "Keep this draft")],
  ["conversation lookup", () => getConversationIdForMatch("qa-match")],
  ["conversation list", () => getConversations("qa-user")],
] as const)("aborts %s when the HTTP connection never responds", async (_name, request) => {
  vi.useFakeTimers();
  vi.spyOn(AbortSignal, "timeout").mockImplementation((ms) => {
    const controller = new AbortController();
    setTimeout(() => controller.abort(new DOMException("Send timeout", "TimeoutError")), ms);
    return controller.signal;
  });
  let received!: (signal: AbortSignal | undefined) => void;
  const transportSignal = new Promise<AbortSignal | undefined>((resolve) => { received = resolve; });
  state.fetch.mockImplementation((_url, init) => {
    received(init?.signal);
    return new Promise((_resolve, reject) => {
      init?.signal?.addEventListener("abort", () => reject(init.signal.reason), { once: true });
    });
  });

  const result = request().catch((error) => error);
  const signal = await transportSignal;
  expect(signal).toBeInstanceOf(AbortSignal);
  await vi.advanceTimersByTimeAsync(8000);
  expect(signal?.aborted).toBe(true);
  expect(await result).toMatchObject({ message: expect.stringMatching(/timeout/i) });
});
