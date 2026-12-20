import type { QueryClient } from "@tanstack/react-query";

type Listing = { user_id: string };
type FeedPage = { items: Listing[] };

export async function hideBlockedListings(client: QueryClient, viewerId: string, blockedId: string) {
  const feed = { queryKey: ["explore-items", viewerId] };
  const saved = { queryKey: ["my-favorites", viewerId], exact: true };
  const focused = {
    queryKey: ["explore-focused-item"],
    predicate: ({ queryKey }: { queryKey: readonly unknown[] }) => queryKey[2] === viewerId,
  };
  const visible = (item: Listing) => item.user_id !== blockedId;

  await Promise.all([feed, saved, focused].map(query => client.cancelQueries(query)));
  client.setQueriesData<FeedPage | Listing[]>(feed, current => {
    if (!current) return current;
    if (Array.isArray(current)) return current.filter(visible);
    return { ...current, items: current.items.filter(visible) };
  });
  client.setQueriesData<Listing[]>(saved, current => current?.filter(visible));
  client.setQueriesData<Listing | null>(focused, current => current?.user_id === blockedId ? null : current);
  for (const query of [feed, saved, focused]) {
    void client.invalidateQueries({ ...query, refetchType: "none" });
  }
}
