export const EXPLORE_FILTERS_KEY = "hypou:explore-filters";
const LEGACY_UNLIMITED_PRICE = 500_000_000;
const FILTERS_STORAGE_VERSION = 2;

export type ExploreFilters = {
  categories: string[];
  valueRange: [number, number | null];
};

export const getInitialExploreFilters = (): ExploreFilters => {
  const defaults: ExploreFilters = { categories: [], valueRange: [0, null] };
  if (typeof window === "undefined") return defaults;
  try {
    const raw = localStorage.getItem(EXPLORE_FILTERS_KEY);
    if (!raw) return defaults;
    const parsed = JSON.parse(raw);
    const range = Array.isArray(parsed?.valueRange) ? parsed.valueRange : defaults.valueRange;
    const min = typeof range[0] === "number" && Number.isFinite(range[0]) ? Math.max(0, range[0]) : 0;
    const legacyUnlimited = parsed?.version !== FILTERS_STORAGE_VERSION && range[1] === LEGACY_UNLIMITED_PRICE;
    const max = typeof range[1] === "number" && Number.isFinite(range[1]) && !legacyUnlimited
      ? Math.max(min, range[1]) : null;
    return {
      categories: Array.isArray(parsed?.categories) ? parsed.categories.filter((category: unknown) => typeof category === "string") : [],
      valueRange: [min, max],
    };
  } catch {
    return defaults;
  }
};

export function saveExploreFilters(filters: ExploreFilters) {
  try {
    localStorage.setItem(EXPLORE_FILTERS_KEY, JSON.stringify({ ...filters, version: FILTERS_STORAGE_VERSION }));
  } catch { /* Filters still work for this session when storage is unavailable. */ }
}

export function parseExplorePrice(input: string): number {
  const value = input.trim().replace(/^R\$\s*/, "");
  // A single dot with one or two following digits can come from a decimal keyboard.
  const normalized = /^\d+\.\d{1,2}$/.test(value) ? value.replace(".", ",") : value;
  if (!/^(?:\d+|\d{1,3}(?:\.\d{3})+)(?:,\d{1,2})?$/.test(normalized)) return NaN;
  const [whole, fraction = ""] = normalized.split(",");
  const cents = Number(whole.replace(/\./g, "")) * 100 + Number(fraction.padEnd(2, "0"));
  return Number.isSafeInteger(cents) ? cents : NaN;
}

export const filterExploreItems = <T extends { category?: string | null; market_value?: number | null }>(items: T[], filters: ExploreFilters): T[] => {
  const [minValue, maxValue] = filters.valueRange;
  return items.filter((item) => {
    const matchesCategory = filters.categories.length === 0 || filters.categories.includes(item.category || "");
    const value = item.market_value || 0;
    return matchesCategory && value >= minValue && (maxValue === null || value <= maxValue);
  });
};
