INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
  'chat-media-private', 'chat-media-private', false, 52428800,
  ARRAY['image/jpeg','image/png','image/webp','image/heic','image/heif',
        'video/mp4','video/webm','video/quicktime','video/x-m4v',
        'audio/webm','audio/ogg','audio/mp4','audio/aac','audio/mpeg',
        'audio/mp3','audio/x-m4a','audio/m4a']
)
ON CONFLICT (id) DO UPDATE SET
  public = false,
  file_size_limit = EXCLUDED.file_size_limit,
  allowed_mime_types = EXCLUDED.allowed_mime_types;

CREATE OR REPLACE FUNCTION public.can_access_private_chat_media(p_name text, p_require_owner boolean DEFAULT false)
RETURNS boolean
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public, storage
AS $$
DECLARE
  _conversation_id uuid;
  _owner_id uuid;
BEGIN
  BEGIN
    _conversation_id := split_part(p_name, '/', 1)::uuid;
    _owner_id := split_part(p_name, '/', 2)::uuid;
  EXCEPTION WHEN invalid_text_representation THEN
    RETURN false;
  END;
  RETURN public.is_conversation_participant(_conversation_id)
    AND (NOT p_require_owner OR _owner_id = auth.uid());
END;
$$;

DROP POLICY IF EXISTS "Participants can read private chat media" ON storage.objects;
CREATE POLICY "Participants can read private chat media"
ON storage.objects FOR SELECT TO authenticated
USING (bucket_id = 'chat-media-private' AND public.can_access_private_chat_media(name, false));

DROP POLICY IF EXISTS "Participants can upload own private chat media" ON storage.objects;
CREATE POLICY "Participants can upload own private chat media"
ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'chat-media-private' AND public.can_access_private_chat_media(name, true));

DROP POLICY IF EXISTS "Owners can delete private chat media" ON storage.objects;
CREATE POLICY "Owners can delete private chat media"
ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'chat-media-private' AND public.can_access_private_chat_media(name, true));

REVOKE ALL ON FUNCTION public.can_access_private_chat_media(text, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_access_private_chat_media(text, boolean) TO authenticated;

CREATE OR REPLACE FUNCTION public.can_access_private_chat_media(p_name text, p_require_owner boolean DEFAULT false)
RETURNS boolean LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public, storage AS $$
DECLARE
  _conversation_id uuid;
  _owner_id uuid;
BEGIN
  BEGIN
    _conversation_id := split_part(p_name, '/', 1)::uuid;
    _owner_id := split_part(p_name, '/', 2)::uuid;
  EXCEPTION WHEN invalid_text_representation THEN
    RETURN false;
  END;
  IF NOT public.is_conversation_participant(_conversation_id) THEN RETURN false; END IF;
  -- Senders need access before publishing; recipients only see attachments still present in chat.
  IF p_require_owner OR _owner_id = auth.uid() THEN RETURN _owner_id = auth.uid(); END IF;
  RETURN EXISTS (
    SELECT 1 FROM public.messages message
    WHERE message.conversation_id = _conversation_id
      AND message.sender_id = _owner_id
      AND message.media_url = 'chat-media-private:' || p_name
      AND message.deleted_at IS NULL
  );
END;
$$;
REVOKE ALL ON FUNCTION public.can_access_private_chat_media(text,boolean) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.can_access_private_chat_media(text,boolean) TO authenticated;

CREATE TABLE public.background_jobs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  kind text NOT NULL CHECK (kind IN ('moderation')),
  dedupe_key text NOT NULL UNIQUE,
  payload jsonb NOT NULL,
  status text NOT NULL DEFAULT 'queued' CHECK (status IN ('queued','running','done','failed')),
  attempts integer NOT NULL DEFAULT 0,
  available_at timestamptz NOT NULL DEFAULT now(),
  locked_until timestamptz,
  lock_token uuid,
  last_error text,
  created_at timestamptz NOT NULL DEFAULT now(),
  finished_at timestamptz
);
ALTER TABLE public.background_jobs ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.background_jobs FROM PUBLIC, anon, authenticated;
GRANT ALL ON public.background_jobs TO service_role;
CREATE POLICY "Service manages background jobs" ON public.background_jobs TO service_role USING (true) WITH CHECK (true);
CREATE INDEX background_jobs_pending_idx ON public.background_jobs (available_at,created_at) WHERE status IN ('queued','running');

ALTER TABLE public.background_jobs DROP CONSTRAINT background_jobs_kind_check;
ALTER TABLE public.background_jobs ADD CONSTRAINT background_jobs_kind_check CHECK(kind IN ('moderation','wishlist','push','account_deletion','chat_media_cleanup','media_cleanup'));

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

CREATE FUNCTION public.can_delete_private_chat_media(p_path text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  IF public.can_access_private_chat_media(p_path, true) IS NOT TRUE THEN RETURN false; END IF;
  PERFORM private.lock_chat_media_path(p_path);
  RETURN NOT EXISTS (
    SELECT 1 FROM public.messages
    WHERE media_url = 'chat-media-private:' || p_path AND deleted_at IS NULL
  );
END;
$$;
REVOKE ALL ON FUNCTION public.can_delete_private_chat_media(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_delete_private_chat_media(text) TO authenticated;

DROP POLICY "Owners can delete private chat media" ON storage.objects;
CREATE POLICY "Owners can delete unreferenced private chat media"
ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'chat-media-private' AND public.can_delete_private_chat_media(name));

CREATE OR REPLACE FUNCTION private.guard_chat_media_reference()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
DECLARE
  media_path text;
BEGIN
  IF starts_with(NEW.media_url, 'chat-media-private:') THEN
    media_path := substr(NEW.media_url, length('chat-media-private:') + 1);
    PERFORM private.require_available_chat_media_path(media_path);
    -- Recheck under the same lock used by direct Storage deletion.
    IF NOT EXISTS (
      SELECT 1 FROM storage.objects WHERE bucket_id = 'chat-media-private' AND name = media_path
    ) THEN RAISE EXCEPTION 'media_not_found'; END IF;
  END IF;
  RETURN NEW;
END;
$$;

CREATE FUNCTION private.queue_staged_chat_media_cleanup()
RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = ''
AS $$
BEGIN
  INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
  VALUES (
    'chat_media_cleanup',
    'staged-chat-media:' || NEW.id,
    jsonb_build_object(
      'media_path', NEW.name,
      'conversation_id', split_part(NEW.name, '/', 1),
      'user_id', split_part(NEW.name, '/', 2)
    ),
    now() + interval '24 hours'
  )
  ON CONFLICT (dedupe_key) DO NOTHING;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.queue_staged_chat_media_cleanup() FROM PUBLIC, anon, authenticated;

CREATE TRIGGER queue_staged_chat_media_cleanup
AFTER INSERT ON storage.objects
FOR EACH ROW
WHEN (
  NEW.bucket_id = 'chat-media-private'
  AND NEW.name ~* '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.][a-z0-9]+$'
)
EXECUTE FUNCTION private.queue_staged_chat_media_cleanup();
