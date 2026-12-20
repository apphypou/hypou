import { beforeEach, expect, it } from 'vitest';
import { filterExploreItems, getInitialExploreFilters, parseExplorePrice, saveExploreFilters } from '@/lib/exploreFilters';
beforeEach(() => localStorage.clear());
const items = [{ id: 'cheap', market_value: 100_000, category: 'Carros & Motos' }, { id: 'expensive', market_value: 1_000_000_000, category: 'Carros & Motos' }];
it('has no maximum by default and includes items above five million reais', () => {
  const filters = getInitialExploreFilters();
  expect(filters.valueRange).toEqual([0, null]);
  expect(filterExploreItems(items, filters)).toEqual(items);
});
it('migrates the old default ceiling to no maximum and preserves the minimum', () => {
  localStorage.setItem('hypou:explore-filters', JSON.stringify({ categories: [], valueRange: [100, 500_000_000] }));
  expect(getInitialExploreFilters().valueRange).toEqual([100, null]);
});
it('preserves explicit finite limits, including zero and values above the old ceiling', () => {
  for (const max of [0, 200_000, 1_500_000_000]) {
    localStorage.setItem('hypou:explore-filters', JSON.stringify({ categories: [], valueRange: [0, max] }));
    expect(getInitialExploreFilters().valueRange).toEqual([0, max]);
  }
  expect(filterExploreItems(items, { categories: [], valueRange: [0, 200_000] })).toEqual([items[0]]);
  expect(filterExploreItems(items, { categories: [], valueRange: [200_000, null] })).toEqual([items[1]]);
});
it('persists an unlimited maximum and still applies category filters', () => {
  localStorage.setItem('hypou:explore-filters', JSON.stringify({ categories: ['Carros & Motos'], valueRange: [0, null] }));
  const filters = getInitialExploreFilters();
  expect(filterExploreItems([...items, { id: 'book', category: 'Livros', market_value: 100 }], filters)).toEqual(items);
});
it('retains an explicit maximum at the former end of the slider after reopening', () => {
  const filters = { categories: [], valueRange: [0, 500_000_000] as [number, number | null] };
  saveExploreFilters(filters);
  expect(getInitialExploreFilters()).toEqual(filters);
  expect(filterExploreItems(items, getInitialExploreFilters())).toEqual([items[0]]);
});
it.each([
  ['0', 0], ['12', 1200], ['12,3', 1230], ['12.34', 1234], ['R$ 1.250,90', 125090], ['12,345', NaN], ['-1', NaN], ['1e3', NaN],
])('converts a price typed as %s without rounding the filter', (input, cents) => {
  expect(parseExplorePrice(input)).toBe(cents);
});
