CREATE TABLE public.runtime_settings(name text PRIMARY KEY,value text NOT NULL);
ALTER TABLE public.runtime_settings ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.runtime_settings FROM PUBLIC,anon,authenticated;
GRANT ALL ON public.runtime_settings TO service_role;
CREATE POLICY "Service manages runtime settings" ON public.runtime_settings TO service_role USING(true) WITH CHECK(true);
INSERT INTO public.runtime_settings(name,value) VALUES('storage_public_origin','https://gfvqympaaglkplzbocbl.supabase.co');

CREATE OR REPLACE FUNCTION public.validate_item_media_url()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE
  _origin text;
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
  SELECT rtrim(value,'/') INTO _origin FROM public.runtime_settings WHERE name='storage_public_origin';
  IF _origin IS NULL THEN RAISE EXCEPTION 'Storage origin not configured'; END IF;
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
  _prefix := (_origin || '/storage/v1/object/public/')
    || _bucket || '/' || _owner || '/' || NEW.item_id || '/';
  IF _owner IS NULL OR _url IS NULL OR left(_url, length(_prefix)) <> _prefix THEN
    RAISE EXCEPTION 'Item media must use its own Hypou storage bucket';
  END IF;
  _path := substring(_url FROM length((_origin || '/storage/v1/object/public/') || _bucket || '/') + 1);
  IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = _bucket AND name = _path) THEN
    RAISE EXCEPTION 'Item media object is missing';
  END IF;
  IF TG_TABLE_NAME = 'item_videos' AND _thumbnail IS NOT NULL THEN
    _thumbnail_bucket := CASE WHEN _thumbnail LIKE
      (_origin || '/storage/v1/object/public/item-images/%')
      THEN 'item-images' ELSE 'item-videos' END;
    _prefix := (_origin || '/storage/v1/object/public/')
      || _thumbnail_bucket || '/' || _owner || '/' || NEW.item_id || '/';
    IF left(_thumbnail, length(_prefix)) <> _prefix THEN
      RAISE EXCEPTION 'Video thumbnail must belong to this item';
    END IF;
    _path := substring(_thumbnail FROM length((_origin || '/storage/v1/object/public/') || _thumbnail_bucket || '/') + 1);
    IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = _thumbnail_bucket AND name = _path) THEN
      RAISE EXCEPTION 'Video thumbnail object is missing';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;
