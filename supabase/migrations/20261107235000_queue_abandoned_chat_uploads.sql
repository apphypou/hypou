BEGIN;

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

COMMIT;
