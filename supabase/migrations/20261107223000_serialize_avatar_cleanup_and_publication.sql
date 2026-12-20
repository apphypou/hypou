BEGIN;

CREATE TABLE private.avatar_cleanup_reservations (
  object_id uuid PRIMARY KEY REFERENCES storage.objects(id) ON DELETE CASCADE
);
ALTER TABLE private.avatar_cleanup_reservations ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.avatar_cleanup_reservations FROM PUBLIC, anon, authenticated, service_role;

CREATE FUNCTION public.reserve_avatar_cleanup(p_path text)
RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
  candidate uuid;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('hypou:avatar:' || p_path, 0));
  IF public.media_is_referenced('avatars', p_path) THEN RETURN false; END IF;
  SELECT id INTO candidate FROM storage.objects WHERE bucket_id = 'avatars' AND name = p_path;
  IF NOT FOUND THEN RETURN false; END IF;

  INSERT INTO private.avatar_cleanup_reservations (object_id)
  VALUES (candidate)
  ON CONFLICT DO NOTHING;
  RETURN true;
END;
$$;
REVOKE ALL ON FUNCTION public.reserve_avatar_cleanup(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.reserve_avatar_cleanup(text) TO service_role;

CREATE FUNCTION private.guard_avatar_publication()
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
    SELECT 1
    FROM storage.objects o
    JOIN private.avatar_cleanup_reservations r ON r.object_id = o.id
    WHERE o.bucket_id = 'avatars' AND o.name = avatar_path
  ) THEN
    RAISE EXCEPTION 'avatar_cleanup_in_progress';
  END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION private.guard_avatar_publication() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER guard_avatar_publication
BEFORE INSERT OR UPDATE OF avatar_url ON public.profiles
FOR EACH ROW EXECUTE FUNCTION private.guard_avatar_publication();

COMMIT;
