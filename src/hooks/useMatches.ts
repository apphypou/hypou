import { useInfiniteQuery, useQuery, type InfiniteData } from "@tanstack/react-query";
import { getMatchesPage, getMatchCounts, getMatch, type MatchScope, type MatchCursor, type MatchPage, type MatchWithDetails } from "@/services/matchService";
import { useAuth } from "@/hooks/useAuth";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";

function selectUniqueMatches(data: InfiniteData<MatchPage, MatchCursor | undefined>) {
  const matches = new Map<string, MatchWithDetails>();
  for (const page of data.pages) {
    for (const match of page.items) {
      if (!matches.has(match.id)) matches.set(match.id, match);
    }
  }
  return [...matches.values()];
}

export const useMatches = (scope: MatchScope = "all") => {
  const { user } = useAuth();

  // Realtime: any change on matches/match_items where user is involved
  useRealtimeInvalidate(
    [
      { table: "matches", invalidateKeys: [["matches", user?.id]] },
      { table: "match_items", invalidateKeys: [["matches", user?.id]] },
    ],
    !!user,
    { reconcileOnFirstJoin: true },
  );

  const counts = useQuery({ queryKey: ["matches", user?.id, "counts"], queryFn: getMatchCounts, enabled: !!user, networkMode: "always", retry: false, staleTime: 30_000 });
  const query = useInfiniteQuery({
    queryKey: ["matches", user?.id, "pages", scope],
    initialPageParam: undefined as MatchCursor | undefined,
    queryFn: ({ pageParam }) => getMatchesPage(user!.id, scope, pageParam),
    getNextPageParam: lastPage => lastPage.next ?? undefined,
    select: selectUniqueMatches,
    enabled: !!user,
    retry: false,
    networkMode: "always",
    staleTime: 30_000,
    refetchOnMount: true,
    refetchOnReconnect: true,
  });
  return { ...query, counts: counts.data };
};

export const useMatch = (matchId: string | null, live = false) => {
  const { user } = useAuth();

  useRealtimeInvalidate(
    matchId
      ? [
          { table: "matches", filter: `id=eq.${matchId}`, invalidateKeys: [["match", matchId]] },
          { table: "match_items", invalidateKeys: [["match", matchId]] },
        ]
      : [],
    !!user && !!matchId
  );

  return useQuery({
    queryKey: ["match", matchId, user?.id],
    queryFn: () => getMatch(matchId!, user!.id),
    enabled: !!user && !!matchId,
    refetchInterval: live ? (query) => {
      const status = query.state.data?.status;
      return status === "proposal" || status === "accepted" || query.state.data === undefined ? 10_000 : false;
    } : false,
    staleTime: 30_000,
    refetchOnMount: true,
    refetchOnReconnect: true,
  });
};
