BEGIN;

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

COMMIT;
