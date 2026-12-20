CREATE FUNCTION public.enqueue_current_item_moderation(
  p_item_id uuid,
  p_user_id uuid,
  p_item_version timestamptz,
  p_consent_version text
)
RETURNS boolean
LANGUAGE plpgsql
SET search_path = ''
SET timezone = 'UTC'
AS $$
DECLARE
  version_text text;
BEGIN
  SELECT to_jsonb(i.updated_at) #>> '{}'
    INTO version_text
    FROM public.items AS i
    WHERE i.id = p_item_id AND i.user_id = p_user_id
      AND i.updated_at = p_item_version
      AND i.deleted_at IS NULL AND i.status = 'pending_moderation'
    FOR UPDATE;

  IF NOT FOUND THEN
    RETURN false;
  END IF;

  INSERT INTO public.background_jobs AS j (kind, dedupe_key, payload)
  VALUES (
    'moderation',
    'moderation:' || p_item_id || ':' || version_text,
    jsonb_build_object(
      'item_id', p_item_id,
      'user_id', p_user_id,
      'item_version', version_text,
      'ai_consent_version', p_consent_version
    )
  )
  ON CONFLICT (dedupe_key) DO UPDATE SET
    status = 'queued',
    attempts = 0,
    available_at = now(),
    last_error = NULL,
    finished_at = NULL
  WHERE j.status = 'failed';

  RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.enqueue_current_item_moderation(uuid, uuid, timestamptz, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.enqueue_current_item_moderation(uuid, uuid, timestamptz, text) TO service_role;
