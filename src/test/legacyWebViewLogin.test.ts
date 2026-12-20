// @vitest-environment node
import { createClient } from "@supabase/supabase-js";
import { expect, it, vi } from "vitest";

it("exchanges a Google token and keeps cancellation on older Android WebViews", async () => {
  const original = { timeout: AbortSignal.timeout, any: AbortSignal.any };
  const transport = vi.fn(async () => Response.json({
    access_token: "qa", refresh_token: "qa", token_type: "bearer", expires_in: 3600, user: { id: "qa" },
  }));
  try {
    Object.assign(AbortSignal, { timeout: undefined, any: undefined });
    vi.stubGlobal("fetch", transport);
    const { guardAndroidLocalLogout } = await import("@/lib/supabaseFetch");
    const client = createClient("http://127.0.0.1:54321", "local", {
      auth: { autoRefreshToken: false, persistSession: false },
      global: { fetch: guardAndroidLocalLogout(async () => null) },
    });
    const { data, error } = await client.auth.signInWithIdToken({ provider: "google", token: "qa" });
    expect(error).toBeNull();
    expect(data.session?.user.id).toBe("qa");
    expect(transport).toHaveBeenCalledTimes(1);

    vi.useFakeTimers();
    const caller = new AbortController();
    const deadline = AbortSignal.timeout(20);
    const combined = AbortSignal.any([caller.signal, deadline]);
    caller.abort();
    expect(combined.aborted).toBe(true);
    expect(AbortSignal.any([caller.signal]).aborted).toBe(true);
    expect(deadline.aborted).toBe(false);
    vi.advanceTimersByTime(20);
    expect(deadline.aborted).toBe(true);
  } finally {
    Object.assign(AbortSignal, original);
    vi.useRealTimers();
    vi.unstubAllGlobals();
  }
});
