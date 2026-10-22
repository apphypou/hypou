-- Deploy the item-media gateway and signed moderation inputs before this migration.
BEGIN;

CREATE OR REPLACE FUNCTION public.is_public_item_media(p_bucket text, p_path text)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT p_bucket IN ('item-images','item-videos') AND EXISTS (
    SELECT 1 FROM public.items i CROSS JOIN public.runtime_settings r
    WHERE r.name = 'storage_public_origin' AND i.status = 'active'
      AND i.id = CASE WHEN split_part(p_path,'/',2) ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN split_part(p_path,'/',2)::uuid END AND i.user_id::text = split_part(p_path,'/',1)
      AND (
        EXISTS (SELECT 1 FROM public.item_images m WHERE m.item_id = i.id AND p_bucket = 'item-images'
          AND m.image_url IN (r.value || '/functions/v1/item-media/' || p_bucket || '/' || p_path,
            r.value || '/storage/v1/object/public/' || p_bucket || '/' || p_path))
        OR EXISTS (SELECT 1 FROM public.item_videos v WHERE v.item_id = i.id AND (
          (p_bucket = 'item-videos' AND v.video_url IN (r.value || '/functions/v1/item-media/' || p_bucket || '/' || p_path,
            r.value || '/storage/v1/object/public/' || p_bucket || '/' || p_path))
          OR v.thumbnail_url IN (r.value || '/functions/v1/item-media/' || p_bucket || '/' || p_path,
            r.value || '/storage/v1/object/public/' || p_bucket || '/' || p_path)))
      )
  );
$$;
REVOKE ALL ON FUNCTION public.is_public_item_media(text,text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.is_public_item_media(text,text) TO service_role;

CREATE OR REPLACE FUNCTION public.normalize_item_media_url(p_url text, p_bucket text, p_owner uuid, p_item uuid)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE _origin text; _path text; _prefix text;
BEGIN
  SELECT rtrim(value,'/') INTO _origin FROM public.runtime_settings WHERE name='storage_public_origin';
  _prefix := _origin || '/functions/v1/item-media/' || p_bucket || '/';
  IF starts_with(p_url, _prefix) THEN _path := substring(p_url FROM length(_prefix)+1);
  ELSE
    _prefix := _origin || '/storage/v1/object/public/' || p_bucket || '/';
    IF starts_with(p_url, _prefix) THEN _path := substring(p_url FROM length(_prefix)+1); END IF;
  END IF;
  IF _path IS NULL OR p_owner IS NULL OR p_bucket NOT IN ('item-images','item-videos')
    OR split_part(_path,'/',1) <> p_owner::text OR split_part(_path,'/',2) <> p_item::text
    OR _path !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$' THEN
    RAISE EXCEPTION 'Item media must use its own Hypou storage bucket';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM storage.objects WHERE bucket_id = p_bucket AND name = _path) THEN
    RAISE EXCEPTION 'Item media object is missing';
  END IF;
  RETURN _origin || '/functions/v1/item-media/' || p_bucket || '/' || _path;
END;
$$;
REVOKE ALL ON FUNCTION public.normalize_item_media_url(text,text,uuid,uuid) FROM PUBLIC,anon,authenticated;

CREATE OR REPLACE FUNCTION public.validate_item_media_url()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE _owner uuid; _thumb_bucket text;
BEGIN
  SELECT user_id INTO _owner FROM public.items WHERE id = NEW.item_id;
  IF TG_TABLE_NAME = 'item_images' THEN
    NEW.image_url := public.normalize_item_media_url(NEW.image_url, 'item-images', _owner, NEW.item_id);
  ELSE
    NEW.video_url := public.normalize_item_media_url(NEW.video_url, 'item-videos', _owner, NEW.item_id);
    IF NEW.thumbnail_url IS NOT NULL THEN
      _thumb_bucket := CASE WHEN NEW.thumbnail_url LIKE '%/item-images/%' THEN 'item-images' ELSE 'item-videos' END;
      NEW.thumbnail_url := public.normalize_item_media_url(NEW.thumbnail_url, _thumb_bucket, _owner, NEW.item_id);
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

-- Only a URL translation; preserve each item's existing moderation decision.
ALTER TABLE public.item_images DISABLE TRIGGER item_images_require_moderation;
ALTER TABLE public.item_videos DISABLE TRIGGER item_videos_require_moderation;
UPDATE public.item_images SET image_url = image_url;
UPDATE public.item_videos SET video_url = video_url, thumbnail_url = thumbnail_url;
ALTER TABLE public.item_images ENABLE TRIGGER item_images_require_moderation;
ALTER TABLE public.item_videos ENABLE TRIGGER item_videos_require_moderation;

UPDATE storage.buckets SET public = false WHERE id IN ('item-images','item-videos');
DROP POLICY IF EXISTS "Item images are publicly accessible" ON storage.objects;
DROP POLICY IF EXISTS "Anyone can view item videos storage" ON storage.objects;

-- RLS on items still limits history access to its participants and staff with MFA.
CREATE POLICY "Authorized item media readers" ON storage.objects FOR SELECT TO authenticated USING (
  bucket_id IN ('item-images','item-videos') AND (
    (storage.foldername(storage.objects.name))[1] = (SELECT auth.uid())::text
    OR (SELECT public.is_staff(auth.uid()))
    OR EXISTS (
      SELECT 1 FROM public.items i WHERE i.id = CASE WHEN split_part(storage.objects.name,'/',2) ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN split_part(storage.objects.name,'/',2)::uuid END
        AND i.status NOT IN ('pending_moderation','rejected')
        AND (EXISTS (SELECT 1 FROM public.item_images m WHERE m.item_id=i.id AND bucket_id='item-images'
          AND right(m.image_url,length('/item-images/' || storage.objects.name)) = '/item-images/' || storage.objects.name)
          OR EXISTS (SELECT 1 FROM public.item_videos v WHERE v.item_id=i.id
            AND ((bucket_id='item-videos' AND right(v.video_url,length('/item-videos/' || storage.objects.name)) = '/item-videos/' || storage.objects.name)
              OR right(v.thumbnail_url,length('/' || bucket_id || '/' || storage.objects.name)) = '/' || bucket_id || '/' || storage.objects.name)))
    )
  )
);
CREATE POLICY "Item uploads must belong to an existing owned item" ON storage.objects AS RESTRICTIVE FOR INSERT TO authenticated
WITH CHECK (bucket_id NOT IN ('item-images','item-videos') OR EXISTS (
  SELECT 1 FROM public.items i WHERE i.id = CASE WHEN split_part(storage.objects.name,'/',2) ~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN split_part(storage.objects.name,'/',2)::uuid END
    AND i.user_id=(SELECT auth.uid()) AND split_part(storage.objects.name,'/',1)=i.user_id::text
    AND storage.objects.name ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
    AND i.status <> 'deleted'
));
COMMIT;
