CREATE FUNCTION public.replace_item_video_if_current(
  p_item_id uuid,
  p_expected_video_url text,
  p_video_url text,
  p_thumbnail_url text
)
RETURNS TABLE (id uuid)
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM public.items AS item
    WHERE item.id = p_item_id AND item.user_id = auth.uid()
      AND item.deleted_at IS NULL AND item.status <> 'deleted'
  ) THEN
    RAISE EXCEPTION 'Anúncio indisponível' USING ERRCODE = '42501';
  END IF;

  IF p_expected_video_url IS NULL THEN
    RETURN QUERY
    INSERT INTO public.item_videos AS video (item_id, user_id, video_url, thumbnail_url)
    VALUES (p_item_id, auth.uid(), p_video_url, p_thumbnail_url)
    ON CONFLICT (item_id) DO NOTHING
    RETURNING video.id;
  ELSE
    RETURN QUERY
    UPDATE public.item_videos AS video
    SET video_url = p_video_url, thumbnail_url = p_thumbnail_url
    WHERE video.item_id = p_item_id AND video.user_id = auth.uid()
      AND video.video_url = p_expected_video_url
      AND video.video_url IS DISTINCT FROM p_video_url
    RETURNING video.id;
  END IF;
  IF FOUND THEN RETURN; END IF;

  RETURN QUERY
  SELECT video.id FROM public.item_videos AS video
  WHERE video.item_id = p_item_id AND video.user_id = auth.uid()
    AND video.video_url = p_video_url;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'item_video_changed';
  END IF;
END;
$$;

REVOKE ALL ON FUNCTION public.replace_item_video_if_current(uuid, text, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.replace_item_video_if_current(uuid, text, text, text) TO authenticated;
