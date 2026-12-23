import { createContext, useContext, useSyncExternalStore } from "react";

const query = "(prefers-reduced-motion: reduce)";
function subscribe(onChange: () => void) {
  const media = window.matchMedia(query);
  media.addEventListener("change", onChange);
  return () => media.removeEventListener("change", onChange);
}
export function useSystemReducedMotion() {
  return useSyncExternalStore(subscribe, () => window.matchMedia(query).matches, () => false);
}

const compactQuery = "(max-width: 720px)";
function subscribeCompact(onChange: () => void) {
  const media = window.matchMedia(compactQuery);
  media.addEventListener("change", onChange);
  return () => media.removeEventListener("change", onChange);
}
export function useMarketingCompactLayout() {
  return useSyncExternalStore(subscribeCompact, () => window.matchMedia(compactQuery).matches, () => false);
}

export const MarketingMotionContext = createContext({
  reducedMotion: false,
});

export const useMarketingMotion = () => useContext(MarketingMotionContext);

// Match --mk-ease in Baixar.css for transitions driven by user input.
export const marketingEase = [.23, 1, .32, 1] as const;
