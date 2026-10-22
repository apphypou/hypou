ALTER TABLE public.background_jobs DROP CONSTRAINT background_jobs_kind_check;
ALTER TABLE public.background_jobs ADD CONSTRAINT background_jobs_kind_check
  CHECK (kind IN ('moderation','wishlist','push','account_deletion','chat_media_cleanup'));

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

CREATE OR REPLACE FUNCTION public.soft_delete_message(p_message_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  uid uuid := auth.uid();
  sender uuid;
  conversation_id uuid;
  media_url text;
  prefix text;
BEGIN
  IF uid IS NULL THEN RAISE EXCEPTION 'not_authenticated'; END IF;
  SELECT message.sender_id,message.conversation_id,message.media_url
    INTO sender,conversation_id,media_url
    FROM public.messages message WHERE message.id=p_message_id FOR UPDATE;
  IF sender IS NULL THEN RAISE EXCEPTION 'message_not_found'; END IF;
  IF sender <> uid THEN RAISE EXCEPTION 'only_sender_can_delete'; END IF;
  prefix := 'chat-media-private:' || conversation_id || '/' || uid || '/';
  -- Keep the path in the same transaction before redacting the message so retries can remove the bytes.
  IF media_url LIKE prefix || '%'
    AND substr(media_url,length(prefix)+1) ~ '^[A-Za-z0-9_-]+[.][A-Za-z0-9]+$' THEN
    INSERT INTO public.background_jobs(kind,dedupe_key,payload)
    VALUES ('chat_media_cleanup','chat-media-delete:' || p_message_id,
      jsonb_build_object('media_path',substr(media_url,length('chat-media-private:')+1),
        'conversation_id',conversation_id,'user_id',uid))
    ON CONFLICT(dedupe_key) DO NOTHING;
  END IF;
  PERFORM set_config('hypou.trusted_message_mutation','1',true);
  UPDATE public.messages
    SET content='',media_url=NULL,message_type='text',
      deleted_at=COALESCE(deleted_at,now()),deleted_by=COALESCE(deleted_by,uid)
    WHERE id=p_message_id;
END;
$$;
REVOKE ALL ON FUNCTION public.soft_delete_message(uuid) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.soft_delete_message(uuid) TO authenticated;
