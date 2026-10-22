export function cycleExploreItems<T extends { id: string }>(
  items: T[],
  dismissedItemIds: ReadonlySet<string>,
) {
  const remainingItems = items.filter((item) => !dismissedItemIds.has(item.id));
  return remainingItems.length > 0 || items.length === 0 ? remainingItems : items;
}

export function shouldRecycleExploreFeed(
  itemCount: number,
  visibleItemCount: number,
  isLoading: boolean,
) {
  return !isLoading && itemCount > 0 && visibleItemCount === 0;
}
