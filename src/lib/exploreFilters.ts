export const EXPLORE_FILTERS_KEY = "hypou:explore-filters";
export const EXPLORE_FILTER_SLIDER_MAX_CENTS = 500_000_000;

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
    // The previous slider endpoint was also the default, so treat it as unlimited.
    const max = typeof range[1] === "number" && Number.isFinite(range[1]) && range[1] !== EXPLORE_FILTER_SLIDER_MAX_CENTS
      ? Math.max(min, range[1]) : null;
    return {
      categories: Array.isArray(parsed?.categories) ? parsed.categories.filter((category: unknown) => typeof category === "string") : [],
      valueRange: [min, max],
    };
  } catch {
    return defaults;
  }
};

export const filterExploreItems = <T extends { category?: string | null; market_value?: number | null }>(items: T[], filters: ExploreFilters): T[] => {
  const [minValue, maxValue] = filters.valueRange;
  return items.filter((item) => {
    const matchesCategory = filters.categories.length === 0 || filters.categories.includes(item.category || "");
    const value = item.market_value || 0;
    return matchesCategory && value >= minValue && (maxValue === null || value <= maxValue);
  });
};
