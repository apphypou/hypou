CREATE INDEX IF NOT EXISTS matches_user_a_created_id_idx ON public.matches(user_a_id,created_at DESC,id DESC);
CREATE INDEX IF NOT EXISTS matches_user_b_created_id_idx ON public.matches(user_b_id,created_at DESC,id DESC);
CREATE OR REPLACE FUNCTION public.my_match_counts()
RETURNS jsonb LANGUAGE sql STABLE SECURITY INVOKER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'all',count(*),
    'received',count(*) FILTER (WHERE user_b_id=(SELECT auth.uid()) AND status NOT IN ('rejected','completed','cancelled')),
    'sent',count(*) FILTER (WHERE user_a_id=(SELECT auth.uid()) AND status NOT IN ('rejected','completed','cancelled')),
    'cancelled',count(*) FILTER (WHERE status IN ('rejected','cancelled')),
    'completed',count(*) FILTER (WHERE status='completed')
  ) FROM public.matches WHERE user_a_id=(SELECT auth.uid()) OR user_b_id=(SELECT auth.uid());
$$;
REVOKE ALL ON FUNCTION public.my_match_counts() FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.my_match_counts() TO authenticated;
