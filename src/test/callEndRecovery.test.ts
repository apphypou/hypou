import { beforeEach, describe, expect, it, vi } from "vitest";

const { getSession, from } = vi.hoisted(() => ({ getSession: vi.fn(), from: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { auth: { getSession }, from } }));

import { endCall, reconcilePendingCallEnds } from "@/services/callService";

describe("call end recovery", () => {
  const owner = "participant-a";
  const call = "call-a";
  const activeStatuses = vi.fn();
  const result = vi.fn();
  const headers = vi.fn();

  const signInAs = (userId: string) => {
    getSession.mockResolvedValue({ data: { session: { user: { id: userId }, access_token: userId } } });
  };

  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
    signInAs(owner);
    result.mockResolvedValue({ error: null });
    headers.mockReturnValue({ abortSignal: result });
    activeStatuses.mockReturnValue({ setHeader: headers });
    from.mockReturnValue({
      update: () => ({ eq: () => ({ in: activeStatuses }) }),
    });
  });

  it("retains the call on a network failure and clears it after a confirmed retry", async () => {
    result.mockResolvedValueOnce({ error: new Error("Offline") });
    await expect(endCall(call, owner)).rejects.toThrow("Offline");
    await reconcilePendingCallEnds(owner);
    await reconcilePendingCallEnds(owner);
    expect(result).toHaveBeenCalledTimes(2);
    expect(activeStatuses).toHaveBeenCalledWith("status", ["ringing", "accepted"]);
  });

  it("uses only the account that queued the call", async () => {
    const other = "participant-b";
    signInAs(other);
    await endCall(call, owner);
    await reconcilePendingCallEnds(other);
    expect(from).not.toHaveBeenCalled();

    signInAs(owner);
    await reconcilePendingCallEnds(owner);
    expect(headers).toHaveBeenCalledWith("Authorization", `Bearer ${owner}`);
  });

  it("coalesces a reconnect with an in-flight end request", async () => {
    await Promise.all([endCall(call, owner), reconcilePendingCallEnds(owner)]);
    expect(result).toHaveBeenCalledTimes(1);
  });
});
