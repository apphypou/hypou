-- Clients read the filtered view; raw rows must not bypass block/avatar guards.
ALTER VIEW public.public_profiles SET (security_invoker = false, security_barrier = true);
REVOKE ALL ON public.profile_directory FROM PUBLIC, anon, authenticated;

CREATE FUNCTION public.get_my_blocked_users()
RETURNS TABLE(user_id uuid, display_name text, avatar_url text, blocked_at timestamptz)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT b.blocked_id, coalesce(p.display_name, 'Usuário bloqueado'),
    CASE WHEN p.avatar_url LIKE (
      SELECT rtrim(s.value, '/') || '/storage/v1/object/public/avatars/'
      FROM public.runtime_settings s WHERE s.name = 'storage_public_origin'
    ) || '%' THEN p.avatar_url ELSE NULL END,
    b.created_at
  FROM public.blocked_users b
  LEFT JOIN public.profile_directory p ON p.user_id = b.blocked_id
  WHERE b.blocker_id = auth.uid()
  ORDER BY b.created_at DESC, b.blocked_id;
$$;
REVOKE ALL ON FUNCTION public.get_my_blocked_users() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_my_blocked_users() TO authenticated;
