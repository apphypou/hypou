CREATE TABLE public.conversations (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  match_id UUID NOT NULL UNIQUE REFERENCES public.matches(id) ON DELETE CASCADE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;

CREATE TABLE public.messages (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  sender_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  content TEXT NOT NULL,
  read_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.is_conversation_participant(_conversation_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.conversations c
    JOIN public.matches m ON m.id = c.match_id
    WHERE c.id = _conversation_id
    AND (m.user_a_id = auth.uid() OR m.user_b_id = auth.uid())
  );
$$;

CREATE OR REPLACE FUNCTION public.create_conversation_on_accept()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF OLD.status IS DISTINCT FROM 'accepted' AND NEW.status='accepted' THEN
    INSERT INTO public.conversations(match_id) VALUES (NEW.id) ON CONFLICT (match_id) DO NOTHING;
  END IF;
  RETURN NEW;
END; $$;
DROP TRIGGER IF EXISTS trg_create_conversation_on_accept ON public.matches;
CREATE TRIGGER trg_create_conversation_on_accept AFTER UPDATE ON public.matches
  FOR EACH ROW EXECUTE FUNCTION public.create_conversation_on_accept();

DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='conversations_match_id_key') THEN
    ALTER TABLE public.conversations ADD CONSTRAINT conversations_match_id_key UNIQUE (match_id);
  END IF;
END $$;

ALTER TABLE public.profiles ADD COLUMN chat_terms_accepted_at timestamptz DEFAULT NULL;;

ALTER TABLE public.messages ADD COLUMN IF NOT EXISTS message_type text NOT NULL DEFAULT 'text';
ALTER TABLE public.messages ADD COLUMN IF NOT EXISTS media_url text;

alter table public.messages
  add column if not exists deleted_at timestamptz,
  add column if not exists deleted_by uuid references auth.users(id);

CREATE OR REPLACE FUNCTION public.is_conversation_blocked(p_conversation_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1
    FROM public.conversations conversation
    JOIN public.matches proposal_match ON proposal_match.id = conversation.match_id
    WHERE conversation.id = p_conversation_id
      AND auth.uid() IN (proposal_match.user_a_id, proposal_match.user_b_id)
      AND EXISTS (
        SELECT 1
        FROM public.blocked_users block
        WHERE (block.blocker_id = proposal_match.user_a_id AND block.blocked_id = proposal_match.user_b_id)
           OR (block.blocker_id = proposal_match.user_b_id AND block.blocked_id = proposal_match.user_a_id)
      )
  );
$$;

REVOKE ALL ON FUNCTION public.is_conversation_blocked(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_conversation_blocked(uuid) TO authenticated;

DROP POLICY IF EXISTS "Participants can view messages" ON public.messages;
CREATE POLICY "Participants can view messages" ON public.messages
  FOR SELECT TO authenticated USING (is_conversation_participant(conversation_id));

-- conversations: restrict to authenticated
DROP POLICY IF EXISTS "Match participants can view conversations" ON public.conversations;
CREATE POLICY "Match participants can view conversations" ON public.conversations
  FOR SELECT TO authenticated USING (is_match_participant(match_id));

DROP POLICY IF EXISTS "Match participants can insert conversations" ON public.conversations;
CREATE POLICY "Match participants can insert conversations" ON public.conversations
  FOR INSERT TO authenticated WITH CHECK (is_match_participant(match_id));

DROP TRIGGER IF EXISTS reject_suspended_message_write ON public.messages;
CREATE TRIGGER reject_suspended_message_write
  BEFORE INSERT ON public.messages
  FOR EACH ROW EXECUTE FUNCTION public.reject_suspended_user_action();

DROP POLICY IF EXISTS "Participants can send messages" ON public.messages;
CREATE POLICY "Participants can send messages"
ON public.messages FOR INSERT TO authenticated
WITH CHECK (
  auth.uid() = sender_id
  AND public.is_conversation_participant(conversation_id)
  AND NOT public.is_conversation_blocked(conversation_id)
);
REVOKE INSERT ON TABLE public.messages FROM authenticated;
GRANT INSERT (conversation_id, sender_id, content, message_type, media_url)
  ON TABLE public.messages TO authenticated;

CREATE OR REPLACE FUNCTION public.enforce_messages_insert_guard()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = public
AS $$
DECLARE
  _private_prefix text := 'chat-media-private:' || NEW.conversation_id::text || '/' || auth.uid()::text || '/';
  _legacy_prefix text := 'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/chat-media/' || auth.uid()::text || '/';
BEGIN
  IF current_user <> 'authenticated' THEN RETURN NEW; END IF;
  IF NEW.sender_id IS DISTINCT FROM auth.uid()
     OR NEW.message_type NOT IN ('text', 'image', 'video', 'audio')
     OR NEW.read_at IS NOT NULL OR NEW.deleted_at IS NOT NULL OR NEW.deleted_by IS NOT NULL
     OR length(btrim(COALESCE(NEW.content, ''))) > 4000
     OR (NEW.message_type = 'text' AND length(btrim(COALESCE(NEW.content, ''))) = 0)
     OR (NEW.message_type = 'text' AND NEW.media_url IS NOT NULL)
     OR (NEW.message_type <> 'text' AND (
       NEW.media_url IS NULL
       OR (NEW.media_url NOT LIKE _private_prefix AND NEW.media_url NOT LIKE _legacy_prefix)
     )) THEN
    RAISE EXCEPTION 'invalid_message_insert';
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS enforce_messages_insert_guard ON public.messages;
CREATE TRIGGER enforce_messages_insert_guard
BEFORE INSERT ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.enforce_messages_insert_guard();

REVOKE ALL ON FUNCTION public.enforce_messages_insert_guard() FROM PUBLIC, anon, authenticated;

ALTER TABLE public.messages ADD COLUMN recipient_id uuid;
UPDATE public.messages msg SET recipient_id=CASE WHEN msg.sender_id=m.user_a_id THEN m.user_b_id ELSE m.user_a_id END
  FROM public.conversations c JOIN public.matches m ON m.id=c.match_id WHERE c.id=msg.conversation_id;
CREATE OR REPLACE FUNCTION public.set_message_recipient()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  SELECT CASE WHEN NEW.sender_id=m.user_a_id THEN m.user_b_id ELSE m.user_a_id END
    INTO NEW.recipient_id FROM public.conversations c JOIN public.matches m ON m.id=c.match_id
    WHERE c.id=NEW.conversation_id;
  RETURN NEW;
END;
$$;
CREATE TRIGGER set_message_recipient BEFORE INSERT OR UPDATE ON public.messages
  FOR EACH ROW EXECUTE FUNCTION public.set_message_recipient();
REVOKE ALL ON FUNCTION public.set_message_recipient() FROM PUBLIC,anon,authenticated;
CREATE INDEX messages_recipient_unread_idx ON public.messages(recipient_id) WHERE read_at IS NULL AND deleted_at IS NULL;

ALTER TABLE public.messages ADD COLUMN request_id uuid;

CREATE UNIQUE INDEX messages_sender_request_idx
  ON public.messages (conversation_id, sender_id, request_id)
  WHERE request_id IS NOT NULL;

CREATE OR REPLACE FUNCTION public.enforce_messages_update_guard()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  _uid uuid := auth.uid();
  _trusted boolean := COALESCE(current_setting('hypou.trusted_message_mutation', true), '') = '1';
BEGIN
  IF NEW.id IS DISTINCT FROM OLD.id
     OR NEW.conversation_id IS DISTINCT FROM OLD.conversation_id
     OR NEW.sender_id IS DISTINCT FROM OLD.sender_id
     OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
    RAISE EXCEPTION 'Cannot modify identity fields of a message';
  END IF;
  IF NOT _trusted AND (
    NEW.content IS DISTINCT FROM OLD.content
    OR NEW.media_url IS DISTINCT FROM OLD.media_url
    OR NEW.message_type IS DISTINCT FROM OLD.message_type
    OR NEW.deleted_at IS DISTINCT FROM OLD.deleted_at
    OR NEW.deleted_by IS DISTINCT FROM OLD.deleted_by
  ) THEN
    RAISE EXCEPTION 'Message content can only be changed by server actions';
  END IF;
  IF NEW.read_at IS DISTINCT FROM OLD.read_at AND _uid = OLD.sender_id THEN
    RAISE EXCEPTION 'Sender cannot change read_at';
  END IF;
  IF OLD.read_at IS NOT NULL AND NEW.read_at IS NULL THEN
    RAISE EXCEPTION 'read_at cannot be unset';
  END IF;
  IF NEW.read_at IS DISTINCT FROM OLD.read_at THEN NEW.read_at := coalesce(OLD.read_at,now()); END IF;
  RETURN NEW;
END;
$function$;

DROP TRIGGER IF EXISTS trg_messages_update_guard ON public.messages;
CREATE TRIGGER trg_messages_update_guard
BEFORE UPDATE ON public.messages
FOR EACH ROW EXECUTE FUNCTION public.enforce_messages_update_guard();

DROP POLICY IF EXISTS "Participants can update messages" ON public.messages;
CREATE POLICY "Participants can update messages" ON public.messages
FOR UPDATE TO authenticated
USING (is_conversation_participant(conversation_id))
WITH CHECK (is_conversation_participant(conversation_id));

REVOKE UPDATE ON TABLE public.messages FROM PUBLIC, anon, authenticated;
GRANT UPDATE (read_at) ON TABLE public.messages TO authenticated;

REVOKE INSERT ON public.messages FROM anon,authenticated;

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

  IF p_request_id IS NOT NULL THEN
    IF p_message_type NOT IN ('text', 'audio') THEN RAISE EXCEPTION 'invalid_message_request_id'; END IF;
    PERFORM pg_advisory_xact_lock(hashtextextended(p_conversation_id::text || ':' || _uid::text || ':' || p_request_id::text, 0));

    SELECT * INTO _message FROM public.messages
      WHERE conversation_id = p_conversation_id AND sender_id = _uid AND request_id = p_request_id;
    IF FOUND THEN
      IF _message.deleted_at IS NULL AND (
        _message.message_type IS DISTINCT FROM p_message_type
        OR _message.content IS DISTINCT FROM _content
        OR _message.media_url IS DISTINCT FROM p_media_url
      ) THEN
        RAISE EXCEPTION 'message_request_conflict';
      END IF;
      RETURN _message;
    END IF;
  END IF;

  IF p_message_type <> 'text' AND NOT EXISTS(SELECT 1 FROM storage.objects o
    WHERE o.bucket_id='chat-media-private' AND o.name=substr(p_media_url,length('chat-media-private:')+1)
      AND o.metadata->>'mimetype' LIKE p_message_type || '/%') THEN RAISE EXCEPTION 'media_not_found'; END IF;

  INSERT INTO public.messages (conversation_id, sender_id, content, message_type, media_url, request_id)
  VALUES (p_conversation_id, _uid, _content, p_message_type, p_media_url, p_request_id)
  RETURNING * INTO _message;
  RETURN _message;
END;
$function$;

REVOKE ALL ON FUNCTION public.send_message(uuid, text, text, text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.send_message(uuid, text, text, text, uuid) TO authenticated;
