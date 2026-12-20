BEGIN;

CREATE FUNCTION private.is_staged_item_media_path(p_bucket text, p_path text)
RETURNS boolean LANGUAGE sql IMMUTABLE SET search_path = ''
AS $$
  SELECT p_bucket IN ('item-images', 'item-videos')
    AND p_path ~* '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/(thumb_)?[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.][a-z0-9]+$'
    AND (p_bucket = 'item-images' OR NOT starts_with(lower(split_part(p_path, '/', 3)), 'thumb_'));
$$;

CREATE FUNCTION private.queue_staged_item_media_cleanup()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF private.is_staged_item_media_path(NEW.bucket_id, NEW.name) IS NOT TRUE THEN RETURN NEW; END IF;

  INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
  VALUES (
    'media_cleanup',
    'staged-item-media:' || NEW.id,
    jsonb_build_object('bucket', NEW.bucket_id, 'media_path', NEW.name, 'user_id', split_part(NEW.name, '/', 1)),
    now() + interval '24 hours'
  )
  ON CONFLICT (dedupe_key) DO NOTHING;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.is_staged_item_media_path(text,text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION private.queue_staged_item_media_cleanup() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER queue_staged_item_media_cleanup
AFTER INSERT ON storage.objects
FOR EACH ROW
WHEN (NEW.bucket_id IN ('item-images', 'item-videos'))
EXECUTE FUNCTION private.queue_staged_item_media_cleanup();

INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
SELECT
  'media_cleanup',
  'staged-item-media:' || o.id,
  jsonb_build_object('bucket', o.bucket_id, 'media_path', o.name, 'user_id', split_part(o.name, '/', 1)),
  now() + interval '24 hours'
FROM storage.objects o
WHERE o.bucket_id IN ('item-images', 'item-videos')
  AND private.is_staged_item_media_path(o.bucket_id, o.name)
  AND NOT public.media_is_referenced(o.bucket_id, o.name)
ON CONFLICT (dedupe_key) DO NOTHING;

COMMIT;
