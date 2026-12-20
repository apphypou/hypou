import { beforeEach, describe, expect, it, vi } from "vitest";

const rpc = vi.fn();
const storage = vi.fn();
const single = vi.fn();
const writeAbort = vi.fn(() => ({ single }));
const select = vi.fn(() => ({ single, abortSignal: writeAbort }));
const upsert = vi.fn(() => ({ select }));
const eq = vi.fn(() => ({ select }));
const update = vi.fn(() => ({ eq }));
const readSingle = vi.fn();
const readAbort = vi.fn(() => ({ single: readSingle }));
const readEq = vi.fn(() => ({ abortSignal: readAbort }));
const readSelect = vi.fn(() => ({ eq: readEq }));
const from = vi.fn(() => ({ upsert, update, select: readSelect }));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: { from, rpc, storage: { from: storage } },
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

  it("bounds the profile write and checks whether an interrupted edit was saved", async () => {
    const patch = { display_name: "Nome novo", bio: "Bio nova" };
    const persisted = { user_id: "user-1", ...patch };
    const deadline = AbortSignal.abort(new DOMException("Timeout", "TimeoutError"));
    const timeout = vi.spyOn(AbortSignal, "timeout").mockReturnValue(deadline);
    single.mockResolvedValue({ data: null, error: deadline.reason, status: 0 });
    readSingle.mockResolvedValue({ data: persisted, error: null });

    try {
      const { updateProfile } = await import("@/services/profileService");
      await expect(updateProfile("user-1", patch)).resolves.toEqual(persisted);
      expect(writeAbort).toHaveBeenCalledWith(deadline);
      expect(timeout).toHaveBeenCalledWith(8000);
    } finally {
      timeout.mockRestore();
    }
  });

  it("recovers a committed avatar when the write response is lost", async () => {
    const patch = { avatar_url: "https://example.test/avatar-new.jpg" };
    const persisted = { user_id: "user-1", ...patch };
    single.mockResolvedValue({ data: null, error: new Error("connection closed") });
    readSingle.mockResolvedValue({ data: persisted, error: null });

    const { updateProfile } = await import("@/services/profileService");
    await expect(updateProfile("user-1", patch)).resolves.toEqual(persisted);
    expect(readEq).toHaveBeenCalledWith("user_id", "user-1");
  });

  it("preserves the write failure if the photo or another requested field was not saved", async () => {
    const patch = { display_name: "Nome novo", avatar_url: "https://example.test/avatar-new.jpg" };
    const failure = new Error("connection closed");
    single.mockResolvedValue({ data: null, error: failure });
    readSingle.mockResolvedValue({ data: { ...patch, display_name: "Nome antigo" }, error: null });

    const { updateProfile } = await import("@/services/profileService");
    await expect(updateProfile("user-1", patch)).rejects.toBe(failure);
    readSingle.mockResolvedValue({ data: { ...patch, avatar_url: "https://example.test/avatar-old.jpg" }, error: null });
    await expect(updateProfile("user-1", patch)).rejects.toBe(failure);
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

it.each([true, false])("publishes only a confirmed avatar when its upload receipt is lost (%s)", async (saved) => {
  const uploadError = new Error("Upload receipt lost");
  const upload = vi.fn().mockResolvedValue({ error: uploadError });
  const exists = vi.fn().mockResolvedValue({ data: saved, error: null });
  const getPublicUrl = vi.fn().mockReturnValue({ data: { publicUrl: "https://qa.test/avatar.png" } });
  storage.mockReturnValue({ upload, exists, getPublicUrl });
  const create = vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:avatar");
  const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => {});
  vi.stubGlobal("Image", class { decode() { return Promise.resolve(); } });
  try {
    const { uploadAvatar } = await import("@/services/profileService");
    const result = uploadAvatar("user-1", new File(["photo"], "avatar.png", { type: "image/png" }));
    if (saved) await expect(result).resolves.toBe("https://qa.test/avatar.png");
    else await expect(result).rejects.toBe(uploadError);
    expect(exists).toHaveBeenCalledWith(upload.mock.calls[0][0]);
    expect(getPublicUrl).toHaveBeenCalledTimes(saved ? 1 : 0);
  } finally {
    create.mockRestore();
    revoke.mockRestore();
    vi.unstubAllGlobals();
  }
});
