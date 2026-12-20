BEGIN;

CREATE FUNCTION private.can_delete_item_media(p_bucket text, p_path text)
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
    WHERE ends_with(split_part(split_part(v.video_url, '?', 1), '#', 1), '/item-videos/' || p_path)
  );
END;
$$;

REVOKE ALL ON FUNCTION private.can_delete_item_media(text,text) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.can_cleanup_item_image_upload(p_path text)
RETURNS boolean LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = ''
AS $$ SELECT private.can_delete_item_media('item-images', p_path); $$;

CREATE OR REPLACE FUNCTION public.can_cleanup_item_video_upload(p_path text)
RETURNS boolean LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = ''
AS $$ SELECT private.can_delete_item_media('item-videos', p_path); $$;

COMMIT;
