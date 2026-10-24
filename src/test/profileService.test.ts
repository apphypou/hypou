import { beforeEach, describe, expect, it, vi } from "vitest";

const rpc = vi.fn();
const single = vi.fn();
const select = vi.fn(() => ({ single }));
const upsert = vi.fn(() => ({ select }));
const eq = vi.fn(() => ({ select }));
const update = vi.fn(() => ({ eq }));
const from = vi.fn(() => ({ upsert, update }));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: { from, rpc },
}));

describe("profile service", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("recreates a missing profile while persisting onboarding data", async () => {
    const persistedProfile = {
      user_id: "user-1",
      display_name: "Evelyn Stasio",
      onboarding_completed: true,
    };
    single.mockResolvedValue({ data: persistedProfile, error: null });

    const { updateProfile } = await import("@/services/profileService");
    await expect(updateProfile("user-1", {
      display_name: "Evelyn Stasio",
      onboarding_completed: true,
    })).resolves.toEqual(persistedProfile);

    expect(from).toHaveBeenCalledWith("profiles");
    expect(upsert).toHaveBeenCalledWith({
      user_id: "user-1",
      display_name: "Evelyn Stasio",
      onboarding_completed: true,
    }, { onConflict: "user_id" });
    expect(select).toHaveBeenCalledWith("*");
    expect(single).toHaveBeenCalledOnce();
  });

  it("does not report success when the profile cannot be persisted", async () => {
    const persistenceError = new Error("profile persistence failed");
    single.mockResolvedValue({ data: null, error: persistenceError });

    const { updateProfile } = await import("@/services/profileService");
    await expect(updateProfile("user-1", { onboarding_completed: true }))
      .rejects.toThrow("profile persistence failed");
  });

  it.each([
    { onboarding_completed: true },
    { product_tour_completed_at: "2026-10-23T00:00:00Z" },
    { avatar_url: "https://example.test/avatar.png" },
  ])("saves a partial profile without attempting an invalid insertion: %j", async (patch) => {
    const persisted = { user_id: "user-1", display_name: "Nome existente", ...patch };
    // PostgreSQL runs the INSERT name guard before resolving an upsert conflict.
    single.mockImplementation(async () => upsert.mock.calls.length
      ? { data: null, error: new Error("invalid_profile_fields") }
      : { data: persisted, error: null });

    const { updateProfile } = await import("@/services/profileService");
    await expect(updateProfile("user-1", patch)).resolves.toEqual(persisted);
    expect(eq).toHaveBeenCalledWith("user_id", "user-1");
  });
});

it("reads only the public completed-trade aggregate and propagates failures", async () => {
  const abortSignal = vi.fn().mockResolvedValue({ data: 1, error: null });
  rpc.mockReturnValue({ abortSignal });
  const { getProfileCompletedTrades } = await import("@/services/profileService");
  await expect(getProfileCompletedTrades("other-user")).resolves.toBe(1);
  expect(rpc).toHaveBeenCalledWith("get_profile_completed_trades", { p_user_id: "other-user" });
  expect(abortSignal).toHaveBeenCalledWith(expect.any(AbortSignal));
  const error = new Error("offline");
  abortSignal.mockResolvedValue({ data: null, error });
  await expect(getProfileCompletedTrades("other-user")).rejects.toBe(error);
});
