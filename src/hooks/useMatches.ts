import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { getMatchesPage, getMatchCounts, getMatch, type MatchScope, type MatchCursor } from "@/services/matchService";
import { useAuth } from "@/hooks/useAuth";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";

export const useMatches = (scope: MatchScope = "all") => {
  const { user } = useAuth();

  // Realtime: any change on matches/match_items where user is involved
  useRealtimeInvalidate(
    [
      { table: "matches", invalidateKeys: [["matches", user?.id]] },
      { table: "match_items", invalidateKeys: [["matches", user?.id]] },
    ],
    !!user
  );

  const counts = useQuery({ queryKey: ["matches", user?.id, "counts"], queryFn: getMatchCounts, enabled: !!user, networkMode: "always", retry: false, staleTime: 30_000 });
  const query = useInfiniteQuery({
    queryKey: ["matches", user?.id, "pages", scope],
    initialPageParam: undefined as MatchCursor | undefined,
    queryFn: ({ pageParam }) => getMatchesPage(user!.id, scope, pageParam),
    getNextPageParam: lastPage => lastPage.next ?? undefined,
    enabled: !!user,
    retry: false,
    networkMode: "always",
    staleTime: 30_000,
    refetchOnMount: true,
    refetchOnReconnect: true,
  });
  return { ...query, data: query.data?.pages.flatMap(page => page.items), counts: counts.data };
};

export const useMatch = (matchId: string | null) => {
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
    queryKey: ["match", matchId],
    queryFn: () => getMatch(matchId!, user!.id),
    enabled: !!user && !!matchId,
    staleTime: 30_000,
    refetchOnMount: true,
    refetchOnReconnect: true,
  });
};
