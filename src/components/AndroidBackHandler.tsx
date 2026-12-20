import { useEffect } from "react";
import { useNavigate } from "react-router-dom";
import { App } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";

export default function AndroidBackHandler() {
  const navigate = useNavigate();

  useEffect(() => {
    if (!Capacitor.isNativePlatform() || Capacitor.getPlatform() !== "android") return;
    let cancelled = false;
    let listener: { remove: () => Promise<void> } | undefined;
    void App.addListener("backButton", ({ canGoBack }) => {
      if (cancelled || document.querySelector("[data-offline-screen]")) return;
      const overlay = document.querySelector(
        '[data-state="open"][role="dialog"], [data-state="open"][role="alertdialog"], [data-state="open"][role="menu"], [data-state="open"][role="listbox"]',
      );
      const inlineBack = document.querySelector<HTMLButtonElement>("button[data-native-back]");
      if (overlay) {
        document.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true, cancelable: true }));
      } else if (inlineBack) {
        inlineBack.click();
      } else if (canGoBack) {
        navigate(-1);
      } else {
        void App.exitApp();
      }
    }).then(handle => {
      if (cancelled) void handle.remove();
      else listener = handle;
    });
    return () => {
      cancelled = true;
      void listener?.remove();
    };
  }, [navigate]);

  return null;
}
