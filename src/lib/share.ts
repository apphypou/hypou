import { Capacitor } from "@capacitor/core";
import { Share } from "@capacitor/share";

const PUBLIC_APP_URL = "https://app.hypou.app";

type ShareContent = {
  title: string;
  text: string;
  url: string;
};

export const buildPublicItemUrl = (itemId: string) =>
  `${PUBLIC_APP_URL}/item/${encodeURIComponent(itemId)}`;

export const buildPublicProfileUrl = (userId: string) =>
  `${PUBLIC_APP_URL}/usuario/${encodeURIComponent(userId)}`;

export const shareContent = async ({ title, text, url }: ShareContent) => {
  if (Capacitor.isNativePlatform()) {
    try {
      await Share.share({ title, text, url, dialogTitle: title });
    } catch (error) {
      if (error && typeof error === "object" && "message" in error && error.message === "Share canceled") {
        throw new DOMException("Compartilhamento cancelado", "AbortError");
      }
      throw error;
    }
    return;
  }

  if (typeof navigator.share === "function") {
    await navigator.share({ title, text, url });
    return;
  }

  if (navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(`${text} ${url}`);
    return;
  }

  throw new Error("Compartilhamento indisponível neste dispositivo.");
};
