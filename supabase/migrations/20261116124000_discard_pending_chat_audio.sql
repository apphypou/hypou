BEGIN;

CREATE FUNCTION public.discard_pending_chat_audio(
  p_conversation_id uuid, p_request_id uuid, p_extension text
)
RETURNS text
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  _uid uuid := auth.uid();
  _path text;
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'not_authenticated'; END IF;
  IF public.is_conversation_participant(p_conversation_id) IS NOT TRUE THEN
    RAISE EXCEPTION 'forbidden';
  END IF;
  IF p_request_id IS NULL OR p_extension IS NULL OR p_extension NOT IN ('webm', 'ogg', 'm4a') THEN
    RAISE EXCEPTION 'invalid_audio_path';
  END IF;

  _path := p_conversation_id::text || '/' || _uid::text || '/' || p_request_id::text || '.' || p_extension;
  -- This reservation shares the lock used by uploads and message references.
  IF NOT public.reserve_chat_media_cleanup(_path) THEN RETURN 'sent'; END IF;

  INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
  VALUES (
    'chat_media_cleanup',
    'discarded-chat-media:' || _path,
    jsonb_build_object('media_path', _path, 'conversation_id', p_conversation_id, 'user_id', _uid),
    now()
  )
  ON CONFLICT (dedupe_key) DO NOTHING;

  RETURN 'discarded';
END;
$$;

REVOKE ALL ON FUNCTION public.discard_pending_chat_audio(uuid, uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.discard_pending_chat_audio(uuid, uuid, text) TO authenticated;

COMMIT;
