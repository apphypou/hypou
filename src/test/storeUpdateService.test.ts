import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { readFileSync } from "node:fs";
import { checkForStoreUpdate, openUpdateStore } from "@/services/storeUpdateService";
const mock = vi.hoisted(() => ({ native: true, platform: "ios", get: vi.fn(), open: vi.fn(), device: vi.fn() }));
vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => mock.native, getPlatform: () => mock.platform } }));
vi.mock("@capawesome/capacitor-app-update", () => ({ AppUpdate: { getAppUpdateInfo: mock.get, openAppStore: mock.open }, AppUpdateAvailability: { UNKNOWN: 0, UPDATE_AVAILABLE: 2 } }));
vi.mock("@capacitor/device", () => ({ Device: { getInfo: mock.device } }));
const info = { currentVersionName: "1.1.3", availableVersionName: "1.1.4", currentVersionCode: "74", availableVersionCode: "75", minimumOsVersion: "15.0", updateAvailability: 2 };
beforeEach(() => {
  mock.native = true; mock.platform = "ios";
  mock.get.mockReset().mockResolvedValue(info); mock.open.mockReset().mockResolvedValue(undefined);
  mock.device.mockReset().mockResolvedValue({ osVersion: "27.0" });
  vi.spyOn(navigator, "onLine", "get").mockReturnValue(true);
});
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });
describe("store update boundary", () => {
  it("checks public iOS storefront and opens the exact app", async () => {
    expect(await checkForStoreUpdate()).toEqual({ key: "ios:1.1.4", store: "App Store" });
    expect(mock.get).toHaveBeenCalledWith({ country: "BR" });
    await openUpdateStore(); expect(mock.open).toHaveBeenCalledWith({ appId: "6776126504" });
  });
  it.each(["1.1.3", "1.1.3.0", "1.1.2", "bad", "1.2-beta"])("does not advertise same, older or invalid store version %s", async version => {
    mock.get.mockResolvedValue({ ...info, availableVersionName: version });
    expect(await checkForStoreUpdate()).toBeNull();
  });
  it("compares version components numerically", async () => {
    mock.get.mockResolvedValue({ ...info, currentVersionName: "1.9", availableVersionName: "1.10" });
    expect(await checkForStoreUpdate()).not.toBeNull();
  });
  it("does not send a newer TestFlight build back to an older public release", async () => {
    mock.get.mockResolvedValue({ ...info, currentVersionName: "1.1.3", availableVersionName: "1.1.2" });
    expect(await checkForStoreUpdate()).toBeNull();
  });
  it("ignores updates incompatible with the installed iOS", async () => {
    mock.get.mockResolvedValue({ ...info, minimumOsVersion: "28.0" });
    expect(await checkForStoreUpdate()).toBeNull();
  });
  it("accepts an equal minimum iOS version", async () => {
    mock.device.mockResolvedValue({ osVersion: "15.0.0" });
    expect(await checkForStoreUpdate()).not.toBeNull();
  });
  it("reports an inconclusive check when OS compatibility cannot be determined", async () => {
    mock.device.mockRejectedValue(new Error("missing plugin"));
    expect(await checkForStoreUpdate()).toBeUndefined();
  });
  it("uses Play eligibility and increasing versionCode, not versionName", async () => {
    mock.platform = "android";
    expect(await checkForStoreUpdate()).toEqual({ key: "android:75", store: "Play Store" });
    expect(mock.device).not.toHaveBeenCalled();
    await openUpdateStore(); expect(mock.open).toHaveBeenCalledWith({ androidPackageName: "app.hypou.mobile", androidStorePackageName: "com.android.vending" });
  });
  it.each(["74", "73", "unknown", undefined])("rejects non-newer Android code %s", async code => {
    mock.platform = "android"; mock.get.mockResolvedValue({ ...info, availableVersionCode: code });
    expect(await checkForStoreUpdate()).toBeNull();
  });
  it.each([1, 3])("does not prompt for unavailable or in-progress state %s", async updateAvailability => {
    mock.get.mockResolvedValue({ ...info, updateAvailability }); expect(await checkForStoreUpdate()).toBeNull();
  });
  it("distinguishes an unknown store response from no update", async () => {
    mock.get.mockResolvedValue({ ...info, updateAvailability: 0 });
    expect(await checkForStoreUpdate()).toBeUndefined();
  });
  it("never checks from the website", async () => {
    mock.native = false; expect(await checkForStoreUpdate()).toBeNull(); expect(mock.get).not.toHaveBeenCalled();
  });
  it("never checks offline", async () => {
    vi.spyOn(navigator, "onLine", "get").mockReturnValue(false);
    expect(await checkForStoreUpdate()).toBeUndefined(); expect(mock.get).not.toHaveBeenCalled();
  });
  it("fails silently for a store or plugin error", async () => {
    mock.get.mockRejectedValue(new Error("store offline")); expect(await checkForStoreUpdate()).toBeUndefined();
  });
  it("returns promptly on timeout and ignores late lookup completion", async () => {
    vi.useFakeTimers(); let resolve!: (value: typeof info) => void;
    mock.get.mockReturnValue(new Promise(r => { resolve = r; }));
    const pending = checkForStoreUpdate(); await vi.advanceTimersByTimeAsync(8000);
    expect(await pending).toBeUndefined(); resolve(info); await Promise.resolve();
  });
  it("registers the store-update and device bridges on both native platforms", () => {
    const spm = readFileSync("ios/App/CapApp-SPM/Package.swift", "utf8");
    expect(spm).toContain("@capawesome/capacitor-app-update"); expect(spm).toContain("@capacitor/device");
    const gradle = readFileSync("android/capacitor.settings.gradle", "utf8");
    expect(gradle).toContain("@capawesome/capacitor-app-update/android"); expect(gradle).toContain("@capacitor/device/android");
    const app = readFileSync("src/App.tsx", "utf8"); expect(app).toContain("<AppUpdatePrompt />");
  });
});
