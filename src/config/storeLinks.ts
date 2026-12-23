export const APP_STORE_URL = "https://apps.apple.com/br/app/hypou/id6776126504";
export const PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=app.hypou.mobile&hl=pt_BR&gl=BR";

export const detectPlatform = (): "ios" | "android" | "desktop" => {
  if (typeof navigator === "undefined") return "desktop";
  const ua = navigator.userAgent || "";
  if (/iPhone|iPad|iPod/i.test(ua)) return "ios";
  if (/Android/i.test(ua)) return "android";
  return "desktop";
};
