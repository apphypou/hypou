// A versão Android aguarda publicação; preencha a URL pública para ativar o download.
export const APP_STORE_URL = "https://apps.apple.com/br/app/hypou/id6776126504";
export const PLAY_STORE_URL: string | null = null;

export const detectPlatform = (): "ios" | "android" | "desktop" => {
  if (typeof navigator === "undefined") return "desktop";
  const ua = navigator.userAgent || "";
  if (/iPhone|iPad|iPod/i.test(ua)) return "ios";
  if (/Android/i.test(ua)) return "android";
  return "desktop";
};
