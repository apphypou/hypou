import { Capacitor } from "@capacitor/core";
import { AppUpdate, AppUpdateAvailability } from "@capawesome/capacitor-app-update";
import { Device } from "@capacitor/device";

export type StoreUpdate = { key: string; store: "App Store" | "Play Store" };
const APP_STORE_ID = "6776126504";
const CHECK_TIMEOUT_MS = 8_000;

/** Numeric dotted versions only. Equal versions with trailing zeroes compare equal. */
function compareVersions(left: string, right: string): number | null {
  if (!/^\d+(\.\d+)*$/.test(left) || !/^\d+(\.\d+)*$/.test(right)) return null;
  const a = left.split(".").map(BigInt), b = right.split(".").map(BigInt);
  for (let i = 0; i < Math.max(a.length, b.length); i++) {
    if ((a[i] ?? 0n) !== (b[i] ?? 0n)) return (a[i] ?? 0n) > (b[i] ?? 0n) ? 1 : -1;
  }
  return 0;
}

async function lookup(): Promise<StoreUpdate | null | undefined> {
  const platform = Capacitor.getPlatform();
  if (platform !== "ios" && platform !== "android") return null;
  // Hypou's public storefront is Brazil. This endpoint never reads TestFlight.
  const info = await AppUpdate.getAppUpdateInfo(platform === "ios" ? { country: "BR" } : undefined);
  if (info.updateAvailability === AppUpdateAvailability.UNKNOWN) return undefined;
  if (info.updateAvailability !== AppUpdateAvailability.UPDATE_AVAILABLE) return null;
  if (platform === "android") {
    const available = info.availableVersionCode;
    if (!available || !/^\d+$/.test(available) || !/^\d+$/.test(info.currentVersionCode)
      || BigInt(available) <= BigInt(info.currentVersionCode)) return null;
    return { key: `android:${available}`, store: "Play Store" };
  }
  const available = info.availableVersionName;
  if (!available || compareVersions(available, info.currentVersionName) !== 1 || !info.minimumOsVersion) return null;
  const device = await Device.getInfo();
  const compatible = compareVersions(device.osVersion, info.minimumOsVersion);
  if (compatible === null || compatible < 0) return null;
  return { key: `ios:${available}`, store: "App Store" };
}

/** Returns null for no actionable update and undefined when the check is inconclusive. */
export async function checkForStoreUpdate(): Promise<StoreUpdate | null | undefined> {
  if (!Capacitor.isNativePlatform()) return null;
  if (!navigator.onLine) return undefined;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    return await Promise.race([
      lookup(),
      new Promise<undefined>(resolve => { timer = setTimeout(() => resolve(undefined), CHECK_TIMEOUT_MS); }),
    ]);
  } catch {
    return undefined;
  } finally {
    clearTimeout(timer);
  }
}

export async function openUpdateStore(): Promise<void> {
  await AppUpdate.openAppStore(Capacitor.getPlatform() === "ios"
    ? { appId: APP_STORE_ID }
    : { androidPackageName: "app.hypou.mobile", androidStorePackageName: "com.android.vending" });
}
