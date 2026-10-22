-- Public profile reads expose active wishes without broadening access to private
-- wishlist rows, paused wishes, notification matches or owner-only mutations.
CREATE INDEX IF NOT EXISTS wishlist_items_user_created_idx
  ON public.wishlist_items(user_id, created_at DESC);

CREATE FUNCTION public.get_profile_wishlist(p_user_id uuid)
RETURNS TABLE(id uuid, name text, category text, brand_model text, details text)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE viewer uuid := auth.uid();
BEGIN
  IF viewer IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  RETURN QUERY
  SELECT w.id, w.name, w.category, w.brand_model, w.details
  FROM public.wishlist_items w
  WHERE w.user_id = p_user_id AND w.is_active
    AND NOT EXISTS (
      SELECT 1 FROM public.blocked_users b
      WHERE (b.blocker_id = viewer AND b.blocked_id = p_user_id)
        OR (b.blocker_id = p_user_id AND b.blocked_id = viewer)
    )
    AND NOT EXISTS (
      SELECT 1 FROM public.user_suspensions s
      WHERE s.user_id = p_user_id AND s.lifted_at IS NULL
    )
  ORDER BY w.created_at DESC, w.id;
END;
$$;
REVOKE ALL ON FUNCTION public.get_profile_wishlist(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_profile_wishlist(uuid) TO authenticated;
