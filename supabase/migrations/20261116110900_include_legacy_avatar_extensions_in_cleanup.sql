BEGIN;

CREATE OR REPLACE FUNCTION private.is_versioned_avatar_path(p_path text)
RETURNS boolean LANGUAGE sql IMMUTABLE SET search_path = ''
AS $$
  SELECT p_path ~* '^[a-f0-9-]{36}/avatar-[a-f0-9-]{36}[.](jpg|jpeg|png|webp|heic|heif)$';
$$;

CREATE OR REPLACE FUNCTION public.queue_staged_avatar_cleanup()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF private.is_versioned_avatar_path(NEW.name) IS NOT TRUE THEN
    RETURN NEW;
  END IF;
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

DROP TRIGGER queue_staged_avatar_cleanup ON storage.objects;
CREATE TRIGGER queue_staged_avatar_cleanup
AFTER INSERT ON storage.objects
FOR EACH ROW WHEN (NEW.bucket_id = 'avatars')
EXECUTE FUNCTION public.queue_staged_avatar_cleanup();

INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
SELECT
  'media_cleanup',
  'staged-avatar:' || o.id,
  jsonb_build_object('bucket', 'avatars', 'media_path', o.name, 'user_id', split_part(o.name, '/', 1)),
  greatest(now(), o.created_at + interval '24 hours')
FROM storage.objects o
WHERE o.bucket_id = 'avatars'
  AND o.name <> lower(o.name)
  AND private.is_versioned_avatar_path(o.name)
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
