BEGIN;

-- Client updates are limited to receipts; content mutations use the owner-checked RPC.
REVOKE UPDATE ON TABLE public.messages FROM PUBLIC, anon, authenticated;
GRANT UPDATE (read_at) ON TABLE public.messages TO authenticated;

CREATE OR REPLACE FUNCTION public.enforce_messages_update_guard()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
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
  RETURN NEW;
END;
$$;

-- Anonymous callers receive the same response for a new or existing address.
DROP FUNCTION public.join_waitlist(text, text);
CREATE FUNCTION public.join_waitlist(p_email text, p_referred_by text DEFAULT NULL)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _email text := lower(btrim(p_email));
  _referral text := NULLIF(lower(btrim(p_referred_by)), '');
BEGIN
  IF _email IS NULL OR length(_email) NOT BETWEEN 3 AND 254
     OR _email !~ '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$'
     OR (_referral IS NOT NULL AND _referral !~ '^[a-f0-9]{12}$') THEN
    RAISE EXCEPTION 'invalid_waitlist_registration';
  END IF;
  PERFORM pg_advisory_xact_lock(hashtext('waitlist_position'));
  IF NOT EXISTS (SELECT 1 FROM public.waitlist WHERE lower(email) = _email) THEN
    INSERT INTO public.waitlist (email, position, referred_by)
    VALUES (_email, (SELECT COALESCE(max(position), 0) + 1 FROM public.waitlist), _referral);
  END IF;
  RETURN jsonb_build_object('accepted', true);
END;
$$;
REVOKE ALL ON FUNCTION public.join_waitlist(text, text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.join_waitlist(text, text) TO anon, authenticated;

-- pg_cron runs as the owner; remote service probes retain explicit access.
REVOKE ALL ON FUNCTION public.record_database_uptime_check() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.record_database_uptime_check() TO service_role;

COMMIT;
