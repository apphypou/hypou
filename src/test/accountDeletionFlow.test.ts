import { createElement, type ReactNode } from "react";
import { act, renderHook, waitFor } from "@testing-library/react";
import { beforeEach, expect, it, vi } from "vitest";
import { requestAccountDeletion } from "../../supabase/functions/delete-account/requestDeletion";

const state = vi.hoisted(() => ({ platform: "android", appleCode: vi.fn(), invoke: vi.fn(), signOut: vi.fn() }));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => true, getPlatform: () => state.platform } }));
vi.mock("@capacitor/app", () => ({ App: { addListener: async () => ({ remove: async () => {} }) } }));
vi.mock("@/lib/nativeSocialAuth", () => ({ authorizeAppleAccountDeletion: state.appleCode }));
vi.mock("@/lib/devicePushToken", () => ({ forgetDevicePushToken: vi.fn(), getRememberedDevicePushToken: () => null }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  functions: { invoke: state.invoke }, auth: {
    getSession: async () => ({ data: { session: {
      user: { id: "owner", identities: [{ provider: "apple" }] }, access_token: "owner-access",
    } } }),
    onAuthStateChange: () => ({ data: { subscription: { unsubscribe() {} } } }), signOut: state.signOut,
  },
} }));
import { AuthProvider, useAuth } from "@/hooks/useAuth";
const wrapper = ({ children }: { children: ReactNode }) => createElement(AuthProvider, { children });
beforeEach(() => {
  vi.clearAllMocks(); state.platform = "android";
  state.invoke.mockResolvedValue({ data: { success: true, scheduled: true, apple_revocation: "manual_required" }, error: null });
  state.signOut.mockResolvedValue({ error: null }); state.appleCode.mockResolvedValue("fresh-code");
});

it("deletes an Apple-linked account from Android without invoking an iOS-only prompt", async () => {
  const { result } = renderHook(useAuth, { wrapper });
  await waitFor(() => expect(result.current.user?.id).toBe("owner"));
  await act(() => result.current.deleteAccount());
  expect(state.appleCode).not.toHaveBeenCalled();
  expect(state.invoke).toHaveBeenCalledWith("delete-account", {
    body: {},
    headers: { Authorization: "Bearer owner-access" },
    signal: expect.any(AbortSignal),
  });
  expect(result.current.user).toBeNull();
});
it("retains fresh Apple authorization on iOS and does not delete on cancellation", async () => {
  state.platform = "ios";
  const { result } = renderHook(useAuth, { wrapper });
  await waitFor(() => expect(result.current.user?.id).toBe("owner"));
  state.appleCode.mockRejectedValueOnce(new Error("cancelled"));
  await expect(act(() => result.current.deleteAccount())).rejects.toThrow("cancelled");
  expect(state.invoke).not.toHaveBeenCalled();
  await act(() => result.current.deleteAccount());
  expect(state.invoke).toHaveBeenCalledWith("delete-account", {
    body: { apple_authorization_code: "fresh-code" },
    headers: { Authorization: "Bearer owner-access" },
    signal: expect.any(AbortSignal),
  });
});
it("queues data deletion without a token and reports manual revocation honestly", async () => {
  const revoke = vi.fn(), enqueue = vi.fn();
  await expect(requestAccountDeletion({ id: "authenticated-owner", appleSubject: "apple-sub" }, undefined, { revoke, enqueue }))
    .resolves.toMatchObject({ scheduled: true, apple_revocation: "manual_required" });
  expect(revoke).not.toHaveBeenCalled(); expect(enqueue).toHaveBeenCalledWith("authenticated-owner");
});
it("requires an authenticated identity and rejects an Apple identity mismatch before enqueueing", async () => {
  const revoke = vi.fn().mockRejectedValue(new Error("Apple identity mismatch")), enqueue = vi.fn();
  await expect(requestAccountDeletion({ id: "" }, "code", { revoke, enqueue })).rejects.toThrow("Unauthorized");
  await expect(requestAccountDeletion({ id: "owner", appleSubject: "expected-sub" }, "code", { revoke, enqueue })).rejects.toThrow("mismatch");
  expect(revoke).toHaveBeenCalledWith("code", "expected-sub"); expect(enqueue).not.toHaveBeenCalled();
});
it("does not claim success when the durable deletion request cannot be saved", async () => {
  await expect(requestAccountDeletion({ id: "owner" }, undefined, { revoke: vi.fn(), enqueue: async () => { throw Error("offline"); } })).rejects.toThrow("offline");
});
