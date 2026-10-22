-- All proposal writes must pass the ownership/block/status checks in the RPC.
-- SECURITY DEFINER RPCs retain access; clients cannot forge matches or add
-- unrelated items to an existing negotiation through PostgREST.
DROP POLICY IF EXISTS "Users can insert proposals" ON public.matches;
DROP POLICY IF EXISTS "Match participants can insert match_items" ON public.match_items;
REVOKE INSERT ON public.matches, public.match_items FROM PUBLIC, anon, authenticated;

-- The current three-argument RPC already defaults cash to zero. Removing the
-- obsolete overload lets old two-argument requests use that implementation,
-- and removes ambiguous SQL/PostgREST overload resolution.
DROP FUNCTION IF EXISTS public.create_proposal(uuid[], uuid);
REVOKE ALL ON FUNCTION public.create_proposal(uuid[], uuid, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_proposal(uuid[], uuid, integer) TO authenticated;
