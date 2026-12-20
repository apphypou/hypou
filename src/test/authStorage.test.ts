import { beforeEach, expect, it, vi } from "vitest";
import { authStorage } from "@/lib/authStorage";

const native = vi.hoisted(() => ({
  platform: "android",
  read: vi.fn(),
  write: vi.fn(),
}));
vi.mock("@capacitor/core", () => ({
  Capacitor: { isNativePlatform: () => native.platform !== "web", getPlatform: () => native.platform },
  registerPlugin: () => ({ read: native.read, write: native.write }),
}));

let sequence = 0;
let key: string;

beforeEach(() => {
  key = `sb-qa-${++sequence}-auth-token`;
  localStorage.clear();
  native.platform = "android";
  native.read.mockReset();
  native.write.mockReset().mockResolvedValue(undefined);
});

it("reads a committed native session once during a burst of sequential SDK reads", async () => {
  native.read.mockResolvedValue({ present: true, value: "saved session" });
  for (let i = 0; i < 37; i++) {
    await expect(authStorage.getItem(key)).resolves.toBe("saved session");
  }
  expect(native.read).toHaveBeenCalledOnce();
});

it("waits for a pending native write before reading the new session", async () => {
  native.read.mockResolvedValue({ present: true, value: "old session" });
  await expect(authStorage.getItem(key)).resolves.toBe("old session");
  let commit!: () => void;
  native.write.mockReturnValueOnce(new Promise<void>(resolve => { commit = resolve; }));

  const writing = authStorage.setItem(key, "new session");
  const observed = vi.fn();
  const reading = authStorage.getItem(key).then(observed);
  await Promise.resolve();
  expect(observed).not.toHaveBeenCalled();
  commit();
  await Promise.all([writing, reading]);
  expect(observed).toHaveBeenCalledWith("new session");
});

it("orders logout after an in-flight migration and exposes only the final session state afterward", async () => {
  localStorage.setItem(key, "legacy session");
  native.read.mockResolvedValue({ present: false });
  let finishMigration!: () => void;
  native.write.mockReturnValueOnce(new Promise<void>(resolve => { finishMigration = resolve; }));

  const migrating = authStorage.getItem(key);
  await Promise.resolve();
  const signingOut = authStorage.removeItem(key);
  const afterLogout = authStorage.getItem(key);
  expect(native.write.mock.calls).toEqual([[{ key, value: "legacy session" }]]);
  finishMigration();
  await expect(migrating).resolves.toBe("legacy session");
  await signingOut;
  await expect(afterLogout).resolves.toBeNull();
  expect(native.write.mock.calls).toEqual([[{ key, value: "legacy session" }], [{ key }]]);
  expect(localStorage.getItem(key)).toBeNull();
});

it("re-reads native storage after an uncertain write or read", async () => {
  native.read.mockRejectedValueOnce(new Error("read rejected"))
    .mockResolvedValueOnce({ present: true, value: "previous session" })
    .mockResolvedValueOnce({ present: true, value: "new session" });
  await expect(authStorage.getItem(key)).rejects.toThrow("Não foi possível ler");
  await expect(authStorage.getItem(key)).resolves.toBe("previous session");

  native.write.mockRejectedValueOnce(new Error("receipt lost"));
  await expect(authStorage.setItem(key, "new session")).rejects.toThrow("Não foi possível gravar");
  await expect(authStorage.getItem(key)).resolves.toBe("new session");
  expect(native.read).toHaveBeenCalledTimes(3);
});

it("commits a previous WebView session before removing its legacy copy", async () => {
  localStorage.setItem(key, "legacy session");
  native.read.mockResolvedValue({ present: false });
  let commit!: () => void;
  native.write.mockReturnValue(new Promise<void>(resolve => { commit = resolve; }));

  const restored = authStorage.getItem(key);
  await Promise.resolve();
  expect(native.write).toHaveBeenCalledWith({ key, value: "legacy session" });
  expect(localStorage.getItem(key)).toBe("legacy session");
  commit();
  await expect(restored).resolves.toBe("legacy session");
  expect(localStorage.getItem(key)).toBeNull();
});

it("does not restore a legacy copy after the native session has been removed", async () => {
  localStorage.setItem(key, "stale session");
  await authStorage.removeItem(key);
  expect(native.write).toHaveBeenCalledWith({ key });
  localStorage.setItem(key, "unflushed legacy copy");
  native.read.mockResolvedValue({ present: true });
  await expect(authStorage.getItem(key)).resolves.toBeNull();
  expect(localStorage.getItem(key)).toBeNull();
});

it("reports a failed native write without storing the new session in the WebView", async () => {
  native.write.mockRejectedValue(new Error("write rejected"));
  await expect(authStorage.setItem(key, "new session")).rejects.toThrow("Não foi possível gravar a sessão");
  expect(localStorage.getItem(key)).toBeNull();
});

it.each(["web", "ios"])("continues to use WebView storage on %s", async (platform) => {
  native.platform = platform;
  await authStorage.setItem(key, "session");
  await expect(authStorage.getItem(key)).resolves.toBe("session");
  await authStorage.removeItem(key);
  await expect(authStorage.getItem(key)).resolves.toBeNull();
  expect(native.write).not.toHaveBeenCalled();
});
