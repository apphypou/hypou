BEGIN;

CREATE TABLE private.retired_avatar_paths (
  path_hash bytea PRIMARY KEY
);
ALTER TABLE private.retired_avatar_paths ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.retired_avatar_paths FROM PUBLIC, anon, authenticated, service_role;

CREATE FUNCTION private.is_versioned_avatar_path(p_path text)
RETURNS boolean LANGUAGE sql IMMUTABLE SET search_path = ''
AS $$
  SELECT p_path ~ '^[a-f0-9-]{36}/avatar-[a-f0-9-]{36}[.](jpg|jpeg|png|webp|heic|heif)$';
$$;
REVOKE ALL ON FUNCTION private.is_versioned_avatar_path(text) FROM PUBLIC, anon, authenticated;

INSERT INTO private.retired_avatar_paths (path_hash)
SELECT sha256(convert_to(o.name, 'UTF8'))
FROM private.avatar_cleanup_reservations r
JOIN storage.objects o ON o.id = r.object_id
WHERE o.bucket_id = 'avatars'
  AND private.is_versioned_avatar_path(o.name)
  AND NOT public.media_is_referenced('avatars', o.name)
ON CONFLICT DO NOTHING;

CREATE OR REPLACE FUNCTION public.reserve_avatar_cleanup(p_path text)
RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  -- Old clients use a reusable name. Only immutable addresses can be retired.
  IF private.is_versioned_avatar_path(p_path) IS NOT TRUE THEN RETURN false; END IF;
  PERFORM pg_advisory_xact_lock(hashtextextended('hypou:avatar:' || p_path, 0));
  IF public.media_is_referenced('avatars', p_path) THEN RETURN false; END IF;
  IF NOT EXISTS (
    SELECT 1 FROM storage.objects WHERE bucket_id = 'avatars' AND name = p_path
  ) THEN RETURN false; END IF;

  INSERT INTO private.retired_avatar_paths (path_hash)
  VALUES (sha256(convert_to(p_path, 'UTF8')))
  ON CONFLICT DO NOTHING;
  RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION private.guard_avatar_publication()
RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
  avatar_path text;
BEGIN
  IF NEW.avatar_url IS NULL THEN RETURN NEW; END IF;
  IF TG_OP = 'UPDATE' AND NEW.avatar_url IS NOT DISTINCT FROM OLD.avatar_url THEN RETURN NEW; END IF;
  avatar_path := split_part(split_part(NEW.avatar_url, '/avatars/', 2), '?', 1);
  PERFORM pg_advisory_xact_lock(hashtextextended('hypou:avatar:' || avatar_path, 0));
  IF EXISTS (
    SELECT 1 FROM private.retired_avatar_paths WHERE path_hash = sha256(convert_to(avatar_path, 'UTF8'))
  ) THEN
    RAISE EXCEPTION 'avatar_cleanup_in_progress';
  END IF;
  RETURN NEW;
END;
$$;

CREATE FUNCTION private.guard_retired_avatar_upload()
RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF NEW.bucket_id = 'avatars' AND private.is_versioned_avatar_path(NEW.name) THEN
    PERFORM pg_advisory_xact_lock(hashtextextended('hypou:avatar:' || NEW.name, 0));
    IF EXISTS (
      SELECT 1 FROM private.retired_avatar_paths WHERE path_hash = sha256(convert_to(NEW.name, 'UTF8'))
    ) THEN
      RAISE EXCEPTION 'avatar_cleanup_in_progress';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION private.guard_retired_avatar_upload() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER guard_retired_avatar_upload
BEFORE INSERT OR UPDATE OF bucket_id, name ON storage.objects
FOR EACH ROW EXECUTE FUNCTION private.guard_retired_avatar_upload();

DROP TABLE private.avatar_cleanup_reservations;

COMMIT;
