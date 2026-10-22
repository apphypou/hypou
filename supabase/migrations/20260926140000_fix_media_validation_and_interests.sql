-- A shared trigger must not resolve columns absent from one of its tables.
CREATE OR REPLACE FUNCTION public.validate_item_media_url()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE
  _media jsonb := to_jsonb(NEW);
  _old jsonb;
  _owner uuid;
  _bucket text := CASE WHEN TG_TABLE_NAME = 'item_images' THEN 'item-images' ELSE 'item-videos' END;
  _url text;
  _prefix text;
  _path text;
  _thumbnail text := _media->>'thumbnail_url';
  _thumbnail_bucket text;
BEGIN
  IF auth.role() = 'service_role' THEN RETURN NEW; END IF;
  _url := _media->>CASE WHEN TG_TABLE_NAME = 'item_images' THEN 'image_url' ELSE 'video_url' END;
  IF TG_OP = 'UPDATE' THEN
    _old := to_jsonb(OLD);
    IF _media->'item_id' IS NOT DISTINCT FROM _old->'item_id'
      AND _media->'image_url' IS NOT DISTINCT FROM _old->'image_url'
      AND _media->'video_url' IS NOT DISTINCT FROM _old->'video_url'
      AND _media->'thumbnail_url' IS NOT DISTINCT FROM _old->'thumbnail_url' THEN
      RETURN NEW;
    END IF;
  END IF;
  SELECT user_id INTO _owner FROM public.items WHERE id = NEW.item_id;
  _prefix := 'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/'
    || _bucket || '/' || _owner || '/' || NEW.item_id || '/';
  IF _owner IS NULL OR _url IS NULL OR left(_url, length(_prefix)) <> _prefix THEN
    RAISE EXCEPTION 'Item media must use its own Hypou storage bucket';
  END IF;
  _path := substring(_url FROM length('https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/' || _bucket || '/') + 1);
  IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = _bucket AND name = _path) THEN
    RAISE EXCEPTION 'Item media object is missing';
  END IF;
  IF TG_TABLE_NAME = 'item_videos' AND _thumbnail IS NOT NULL THEN
    _thumbnail_bucket := CASE WHEN _thumbnail LIKE
      'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/item-images/%'
      THEN 'item-images' ELSE 'item-videos' END;
    _prefix := 'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/'
      || _thumbnail_bucket || '/' || _owner || '/' || NEW.item_id || '/';
    IF left(_thumbnail, length(_prefix)) <> _prefix THEN
      RAISE EXCEPTION 'Video thumbnail must belong to this item';
    END IF;
    _path := substring(_thumbnail FROM length('https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/' || _thumbnail_bucket || '/') + 1);
    IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = _thumbnail_bucket AND name = _path) THEN
      RAISE EXCEPTION 'Video thumbnail object is missing';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

-- Engagement is not an edit to the advertised media.
DROP TRIGGER IF EXISTS item_videos_require_moderation ON public.item_videos;
CREATE TRIGGER item_videos_require_moderation
AFTER INSERT OR UPDATE OF item_id, video_url, thumbnail_url OR DELETE ON public.item_videos
FOR EACH ROW EXECUTE FUNCTION public.item_media_requires_moderation();

-- One transaction: a failed replacement must not erase previous interests.
CREATE OR REPLACE FUNCTION public.replace_user_categories(p_user_id uuid, p_categories text[])
RETURNS void LANGUAGE plpgsql SECURITY INVOKER SET search_path = public AS $$
BEGIN
  IF auth.uid() IS NULL OR auth.uid() <> p_user_id THEN
    RAISE EXCEPTION 'Not authorized';
  END IF;
  IF p_categories IS NULL THEN RAISE EXCEPTION 'Categories are required'; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended(p_user_id::text, 0));
  DELETE FROM public.user_categories WHERE user_id = p_user_id;
  INSERT INTO public.user_categories(user_id, category)
    SELECT p_user_id, category FROM (SELECT DISTINCT unnest(p_categories) AS category) categories;
END;
$$;
REVOKE ALL ON FUNCTION public.replace_user_categories(uuid, text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.replace_user_categories(uuid, text[]) TO authenticated;
