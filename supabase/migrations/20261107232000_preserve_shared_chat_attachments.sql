BEGIN;

CREATE TABLE private.retired_chat_media_paths (path_hash bytea PRIMARY KEY);
ALTER TABLE private.retired_chat_media_paths ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON private.retired_chat_media_paths FROM PUBLIC, anon, authenticated, service_role;

CREATE INDEX messages_active_media_url_idx ON public.messages (media_url)
WHERE media_url IS NOT NULL AND deleted_at IS NULL;

CREATE FUNCTION private.lock_chat_media_path(p_path text)
RETURNS void LANGUAGE sql SECURITY DEFINER SET search_path = ''
AS $$
  SELECT pg_advisory_xact_lock(hashtextextended('hypou:chat-media:' || p_path, 0));
$$;
REVOKE ALL ON FUNCTION private.lock_chat_media_path(text) FROM PUBLIC, anon, authenticated;

CREATE FUNCTION public.reserve_chat_media_cleanup(p_path text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  PERFORM private.lock_chat_media_path(p_path);
  IF EXISTS (
    SELECT 1 FROM public.messages
    WHERE media_url = 'chat-media-private:' || p_path AND deleted_at IS NULL
  ) THEN RETURN false; END IF;

  INSERT INTO private.retired_chat_media_paths (path_hash)
  VALUES (sha256(convert_to(p_path, 'UTF8')))
  ON CONFLICT DO NOTHING;
  RETURN true;
END;
$$;
REVOKE ALL ON FUNCTION public.reserve_chat_media_cleanup(text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.reserve_chat_media_cleanup(text) TO service_role;

CREATE FUNCTION private.require_available_chat_media_path(p_path text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  PERFORM private.lock_chat_media_path(p_path);
  IF EXISTS (
    SELECT 1 FROM private.retired_chat_media_paths WHERE path_hash = sha256(convert_to(p_path, 'UTF8'))
  ) THEN RAISE EXCEPTION 'chat_media_retired'; END IF;
END;
$$;
REVOKE ALL ON FUNCTION private.require_available_chat_media_path(text) FROM PUBLIC, anon, authenticated;

CREATE FUNCTION private.guard_chat_media_reference()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF starts_with(NEW.media_url, 'chat-media-private:') THEN
    PERFORM private.require_available_chat_media_path(substr(NEW.media_url, length('chat-media-private:') + 1));
  END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION private.guard_chat_media_reference() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER guard_chat_media_reference
BEFORE INSERT OR UPDATE OF media_url ON public.messages
FOR EACH ROW EXECUTE FUNCTION private.guard_chat_media_reference();

CREATE FUNCTION private.guard_chat_media_upload()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF NEW.bucket_id = 'chat-media-private' THEN
    PERFORM private.require_available_chat_media_path(NEW.name);
  END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION private.guard_chat_media_upload() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER guard_chat_media_upload
BEFORE INSERT OR UPDATE OF bucket_id, name ON storage.objects
FOR EACH ROW EXECUTE FUNCTION private.guard_chat_media_upload();

COMMIT;
