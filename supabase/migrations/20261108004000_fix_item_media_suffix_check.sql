BEGIN;

CREATE OR REPLACE FUNCTION private.can_delete_item_media(p_bucket text, p_path text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF auth.uid() IS NULL OR p_path IS NULL
    OR split_part(p_path, '/', 1) <> auth.uid()::text
    OR p_path !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
  THEN RETURN false; END IF;

  PERFORM private.lock_item_media_path(p_bucket, p_path);
  IF public.media_is_referenced(p_bucket, p_path) THEN RETURN false; END IF;

  RETURN p_bucket <> 'item-videos' OR NOT EXISTS (
    SELECT 1 FROM public.item_videos v
    WHERE right(split_part(split_part(v.video_url, '?', 1), '#', 1), length('/item-videos/' || p_path)) = '/item-videos/' || p_path
  );
END;
$$;

COMMIT;
