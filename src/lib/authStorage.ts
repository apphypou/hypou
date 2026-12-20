import { Capacitor, registerPlugin } from "@capacitor/core";
import { AuthUnknownError } from "@supabase/supabase-js";

interface AndroidAuthStorage {
  read(options: { key: string }): Promise<{ present: boolean; value?: string }>;
  write(options: { key: string; value?: string }): Promise<void>;
}

let androidStorage: AndroidAuthStorage | undefined;
// GoTrue reads the session before each authenticated request. Share the committed
// value and pending operations within this WebView to avoid queueing bridge calls.
const androidItems = new Map<string, Promise<string | null>>();

function nativeStorage() {
  if (!Capacitor.isNativePlatform() || Capacitor.getPlatform() !== "android") return null;
  return androidStorage ??= registerPlugin<AndroidAuthStorage>("HypouAuthStorage");
}

function rememberAndroidItem(key: string, pending: Promise<string | null>) {
  androidItems.set(key, pending);
  void pending.catch(() => {
    if (androidItems.get(key) === pending) androidItems.delete(key);
  });
  return pending;
}

async function readAndroidItem(native: AndroidAuthStorage, key: string) {
  const saved = await native.read({ key });
  const legacy = localStorage.getItem(key);
  if (!saved.present && legacy !== null) await native.write({ key, value: legacy });
  return saved.present ? saved.value ?? null : legacy;
}

function writeAndroidItem(native: AndroidAuthStorage, key: string, value?: string) {
  const previous = androidItems.get(key);
  return rememberAndroidItem(key, (async () => {
    await previous?.catch(() => {});
    await native.write(value === undefined ? { key } : { key, value });
    localStorage.removeItem(key);
    return value ?? null;
  })());
}

export const authStorage = {
  async getItem(key: string): Promise<string | null> {
    const native = nativeStorage();
    if (!native) return localStorage.getItem(key);
    try {
      const item = androidItems.get(key) ?? rememberAndroidItem(key, readAndroidItem(native, key));
      const value = await item;
      if (localStorage.getItem(key) !== null) localStorage.removeItem(key);
      return value;
    } catch (error) {
      throw new AuthUnknownError("Não foi possível ler a sessão neste aparelho.", error);
    }
  },

  async setItem(key: string, value: string): Promise<void> {
    const native = nativeStorage();
    if (!native) {
      localStorage.setItem(key, value);
      return;
    }
    try {
      await writeAndroidItem(native, key, value);
    } catch (error) {
      throw new AuthUnknownError("Não foi possível gravar a sessão neste aparelho.", error);
    }
  },

  async removeItem(key: string): Promise<void> {
    const native = nativeStorage();
    try {
      if (native) await writeAndroidItem(native, key);
      else localStorage.removeItem(key);
    } catch (error) {
      throw new AuthUnknownError("Não foi possível limpar a sessão neste aparelho.", error);
    }
  },
};
