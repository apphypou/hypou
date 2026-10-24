-- Expose only the aggregate; individual negotiations remain participant-only.
CREATE FUNCTION public.get_profile_completed_trades(p_user_id uuid)
RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT count(*)
  FROM public.matches m
  WHERE auth.uid() IS NOT NULL
    AND EXISTS (SELECT 1 FROM public.public_profiles p WHERE p.user_id = p_user_id)
    AND NOT public.is_user_suspended(p_user_id)
    AND m.status = 'completed'
    AND (m.user_a_id = p_user_id OR m.user_b_id = p_user_id);
$$;
REVOKE ALL ON FUNCTION public.get_profile_completed_trades(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_profile_completed_trades(uuid) TO authenticated;
