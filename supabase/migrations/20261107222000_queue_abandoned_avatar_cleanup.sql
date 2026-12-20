BEGIN;

CREATE FUNCTION public.queue_staged_avatar_cleanup()
RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
  VALUES (
    'media_cleanup',
    'staged-avatar:' || NEW.id,
    jsonb_build_object('bucket', 'avatars', 'media_path', NEW.name, 'user_id', split_part(NEW.name, '/', 1)),
    now() + interval '24 hours'
  )
  ON CONFLICT (dedupe_key) DO NOTHING;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.queue_staged_avatar_cleanup() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER queue_staged_avatar_cleanup
AFTER INSERT ON storage.objects
FOR EACH ROW
WHEN (
  NEW.bucket_id = 'avatars'
  AND NEW.name ~ '^[a-f0-9-]{36}/avatar-[a-f0-9-]{36}[.](jpg|jpeg|png|webp|heic|heif)$'
)
EXECUTE FUNCTION public.queue_staged_avatar_cleanup();

INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
SELECT
  'media_cleanup',
  'staged-avatar:' || o.id,
  jsonb_build_object('bucket', 'avatars', 'media_path', o.name, 'user_id', split_part(o.name, '/', 1)),
  now() + interval '24 hours'
FROM storage.objects o
WHERE o.bucket_id = 'avatars'
  AND o.name ~ '^[a-f0-9-]{36}/avatar-[a-f0-9-]{36}[.](jpg|jpeg|png|webp|heic|heif)$'
  AND NOT public.media_is_referenced('avatars', o.name)
  AND NOT EXISTS (
    SELECT 1 FROM public.background_jobs j
    WHERE j.kind = 'media_cleanup'
      AND j.payload->>'bucket' = 'avatars'
      AND j.payload->>'media_path' = o.name
      AND j.status IN ('queued', 'running')
  )
ON CONFLICT (dedupe_key) DO NOTHING;

COMMIT;
