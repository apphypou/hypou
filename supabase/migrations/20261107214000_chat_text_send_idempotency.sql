BEGIN;

ALTER TABLE public.messages ADD COLUMN request_id uuid;

CREATE UNIQUE INDEX messages_sender_request_idx
  ON public.messages (conversation_id, sender_id, request_id)
  WHERE request_id IS NOT NULL;

DROP FUNCTION public.send_message(uuid, text, text, text);

CREATE OR REPLACE FUNCTION public.send_message(p_conversation_id uuid, p_content text, p_message_type text DEFAULT 'text'::text, p_media_url text DEFAULT NULL::text, p_request_id uuid DEFAULT NULL::uuid)
 RETURNS messages
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  _uid uuid := auth.uid();
  _message public.messages;
  _content text := btrim(COALESCE(p_content, ''), U&'\0009\000A\000B\000C\000D\0020\00A0\1680\2000\2001\2002\2003\2004\2005\2006\2007\2008\2009\200A\2028\2029\202F\205F\3000\FEFF\200B');
  _media_prefix text;
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'not_authenticated'; END IF;
  IF public.is_user_suspended(_uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
  IF NOT public.is_conversation_participant(p_conversation_id) THEN RAISE EXCEPTION 'forbidden'; END IF;
  IF public.is_conversation_blocked(p_conversation_id) THEN RAISE EXCEPTION 'conversation_blocked'; END IF;
  IF NOT EXISTS(SELECT 1 FROM public.profiles WHERE user_id=_uid AND chat_terms_accepted_at IS NOT NULL) THEN RAISE EXCEPTION 'chat_terms_required'; END IF;
  IF NOT EXISTS(SELECT 1 FROM public.conversations c JOIN public.matches m ON m.id=c.match_id WHERE c.id=p_conversation_id AND m.status IN ('accepted','completed')) THEN RAISE EXCEPTION 'conversation_closed'; END IF;
  IF p_message_type NOT IN ('text', 'image', 'video', 'audio') THEN RAISE EXCEPTION 'invalid_message_type'; END IF;
  IF length(_content) > 4000 OR (p_message_type = 'text' AND length(_content) = 0) THEN
    RAISE EXCEPTION 'invalid_message_content';
  END IF;

  _media_prefix := 'chat-media-private:' || p_conversation_id::text || '/' || _uid::text || '/';
  IF p_message_type = 'text' AND p_media_url IS NOT NULL THEN RAISE EXCEPTION 'unexpected_media'; END IF;
  IF p_message_type <> 'text' AND (
    p_media_url IS NULL
    OR p_media_url NOT LIKE _media_prefix || '%'
    OR length(p_media_url) > 600
  ) THEN
    RAISE EXCEPTION 'invalid_media_path';
  END IF;

  IF p_message_type <> 'text' AND NOT EXISTS(SELECT 1 FROM storage.objects o
    WHERE o.bucket_id='chat-media-private' AND o.name=substr(p_media_url,length('chat-media-private:')+1)
      AND o.metadata->>'mimetype' LIKE p_message_type || '/%') THEN RAISE EXCEPTION 'media_not_found'; END IF;
  IF p_request_id IS NOT NULL THEN
    IF p_message_type <> 'text' THEN RAISE EXCEPTION 'invalid_message_request_id'; END IF;
    PERFORM pg_advisory_xact_lock(hashtextextended(p_conversation_id::text || ':' || _uid::text || ':' || p_request_id::text, 0));

    SELECT * INTO _message FROM public.messages
      WHERE conversation_id = p_conversation_id AND sender_id = _uid AND request_id = p_request_id;
    IF FOUND THEN
      IF _message.deleted_at IS NULL AND _message.content IS DISTINCT FROM _content THEN
        RAISE EXCEPTION 'message_request_conflict';
      END IF;
      RETURN _message;
    END IF;
  END IF;

  INSERT INTO public.messages (conversation_id, sender_id, content, message_type, media_url, request_id)
  VALUES (p_conversation_id, _uid, _content, p_message_type, p_media_url, p_request_id)
  RETURNING * INTO _message;
  RETURN _message;
END;
$function$;

REVOKE ALL ON FUNCTION public.send_message(uuid, text, text, text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.send_message(uuid, text, text, text, uuid) TO authenticated;

COMMIT;
