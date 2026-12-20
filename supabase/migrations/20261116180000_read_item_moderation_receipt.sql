CREATE FUNCTION public.my_item_moderation_receipt(p_item_id uuid)
RETURNS TABLE (
  status text,
  moderation_reason text,
  moderation_reason_code text,
  queued boolean
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
SET timezone = 'UTC'
AS $$
  SELECT
    i.status::text,
    i.moderation_reason,
    i.moderation_reason_code,
    i.status = 'pending_moderation' AND EXISTS (
      SELECT 1
      FROM public.background_jobs AS j
      WHERE j.dedupe_key = 'moderation:' || i.id || ':' || (to_jsonb(i.updated_at) #>> '{}')
        AND j.kind = 'moderation'
        AND j.status IN ('queued', 'running')
    )
  FROM public.items AS i
  WHERE i.id = p_item_id
    AND i.user_id = (SELECT auth.uid())
    AND i.deleted_at IS NULL;
$$;

REVOKE ALL ON FUNCTION public.my_item_moderation_receipt(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.my_item_moderation_receipt(uuid) TO authenticated;
