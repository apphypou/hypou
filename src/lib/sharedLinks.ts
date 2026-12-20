import { parseNativeAppUrl } from "./nativeAppUrl";

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const APP_LINK_HOSTS = new Set(["app.hypou.app", "hypou.app", "www.hypou.app"]);
export const validSharedId = (id?: string) => !!id && UUID.test(id);

export const getNativeSharedPathFromUrl = (url: string) => {
  try {
    const native = parseNativeAppUrl(url);
    const parsed = native ?? new URL(url);
    if (!native && (parsed.protocol !== "https:" || !APP_LINK_HOSTS.has(parsed.hostname) || parsed.port || parsed.username || parsed.password)) {
      return null;
    }
    const path = native ? `/${parsed.hostname}${parsed.pathname}` : parsed.pathname;
    const match = /^\/(usuario|item)\/([^/]+)$/.exec(path);
    return match && validSharedId(match[2]) ? path : null;
  } catch { return null; }
};
