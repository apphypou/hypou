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
