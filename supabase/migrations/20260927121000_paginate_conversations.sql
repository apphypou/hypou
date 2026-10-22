-- Bounded previews: never transfer an entire message history to render the inbox.
CREATE INDEX IF NOT EXISTS messages_preview_cursor_idx ON public.messages
  (conversation_id, created_at DESC, id DESC) WHERE deleted_at IS NULL AND message_type <> 'system';
CREATE INDEX IF NOT EXISTS messages_history_cursor_idx ON public.messages (conversation_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS messages_unread_idx ON public.messages (conversation_id, sender_id)
  WHERE read_at IS NULL AND deleted_at IS NULL;

CREATE OR REPLACE FUNCTION public.conversation_page(
  p_mode text DEFAULT 'main', p_limit integer DEFAULT 30,
  p_before timestamptz DEFAULT NULL, p_before_id uuid DEFAULT NULL
) RETURNS SETOF jsonb LANGUAGE sql STABLE SECURITY INVOKER SET search_path = public AS $$
  WITH summaries AS (
    SELECT c.id, c.match_id, c.created_at, m.updated_at, m.status AS match_status,
      m.item_a_id IS NULL AS cash_only, m.cash_amount_cents,
      CASE WHEN m.user_a_id = (SELECT auth.uid()) THEN m.user_b_id ELSE m.user_a_id END AS other_id,
      CASE WHEN m.item_a_id IS NULL OR m.user_a_id = (SELECT auth.uid()) THEN m.item_b_id ELSE m.item_a_id END AS other_item_id,
      CASE WHEN m.user_a_id = (SELECT auth.uid()) THEN m.item_a_id ELSE m.item_b_id END AS my_item_id,
      to_jsonb(preview) AS last_message,
      COALESCE(preview.created_at, m.updated_at, c.created_at) AS last_message_at,
      unread.total AS unread_count, h.opened_at AS hype_opened_at
    FROM public.conversations c JOIN public.matches m ON m.id = c.match_id
    LEFT JOIN LATERAL (
      SELECT msg.* FROM public.messages msg WHERE msg.conversation_id = c.id
        AND msg.deleted_at IS NULL AND msg.message_type <> 'system'
      ORDER BY msg.created_at DESC, msg.id DESC LIMIT 1
    ) preview ON true
    CROSS JOIN LATERAL (
      SELECT count(*) AS total FROM public.messages msg WHERE msg.conversation_id = c.id
        AND msg.sender_id <> (SELECT auth.uid()) AND msg.read_at IS NULL AND msg.deleted_at IS NULL
    ) unread
    LEFT JOIN public.conversation_archives a ON a.conversation_id = c.id AND a.user_id = (SELECT auth.uid())
    LEFT JOIN public.conversation_hype_states h ON h.conversation_id = c.id AND h.user_id = (SELECT auth.uid())
    WHERE (m.user_a_id = (SELECT auth.uid()) OR m.user_b_id = (SELECT auth.uid()))
      AND m.status IN ('accepted','completed','cancelled','rejected')
      AND (p_mode = 'all' OR (p_mode = 'archived' AND a.conversation_id IS NOT NULL)
        OR (p_mode = 'main' AND (a.conversation_id IS NULL OR
          (unread.total > 0 AND preview.sender_id IS DISTINCT FROM (SELECT auth.uid())))))
  ), page AS (
    SELECT * FROM summaries s
    WHERE p_before IS NULL OR (s.last_message_at, s.id) < (p_before, p_before_id)
    ORDER BY s.last_message_at DESC, s.id DESC LIMIT LEAST(GREATEST(p_limit,1),100)
  )
  SELECT (to_jsonb(p) - 'other_id' - 'other_item_id' - 'my_item_id') || jsonb_build_object(
    'other_user', jsonb_build_object('user_id',p.other_id,'display_name',u.display_name,'avatar_url',u.avatar_url),
    'other_item', jsonb_build_object('name',COALESCE(i.name,'Item'),'market_value',COALESCE(i.market_value,0),'image_url',img.image_url),
    'my_item', jsonb_build_object('name',COALESCE(mine.name,'Item'))
  ) FROM page p
  LEFT JOIN public.public_profiles u ON u.user_id = p.other_id
  LEFT JOIN public.items i ON i.id = p.other_item_id
  LEFT JOIN public.items mine ON mine.id = p.my_item_id
  LEFT JOIN LATERAL (SELECT image_url FROM public.item_images WHERE item_id = p.other_item_id ORDER BY position, id LIMIT 1) img ON true
  ORDER BY p.last_message_at DESC, p.id DESC;
$$;
REVOKE ALL ON FUNCTION public.conversation_page(text, integer, timestamptz, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.conversation_page(text, integer, timestamptz, uuid) TO authenticated;

CREATE OR REPLACE FUNCTION public.my_unread_count()
RETURNS bigint LANGUAGE sql STABLE SECURITY INVOKER SET search_path = public AS $$
  SELECT count(*) FROM public.messages msg
  JOIN public.conversations c ON c.id = msg.conversation_id
  JOIN public.matches m ON m.id = c.match_id
  WHERE (m.user_a_id = (SELECT auth.uid()) OR m.user_b_id = (SELECT auth.uid()))
    AND msg.sender_id <> (SELECT auth.uid()) AND msg.read_at IS NULL AND msg.deleted_at IS NULL;
$$;
REVOKE ALL ON FUNCTION public.my_unread_count() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.my_unread_count() TO authenticated;
