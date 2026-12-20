BEGIN;

INSERT INTO public.background_jobs(kind, dedupe_key, payload, available_at)
SELECT
  'chat_media_cleanup',
  'staged-chat-media:' || o.id,
  jsonb_build_object(
    'media_path', o.name,
    'conversation_id', split_part(o.name, '/', 1),
    'user_id', split_part(o.name, '/', 2)
  ),
  now() + interval '24 hours'
FROM storage.objects o
WHERE o.bucket_id = 'chat-media-private'
  AND o.name ~* '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.][a-z0-9]+$'
  AND NOT EXISTS (
    SELECT 1 FROM public.messages m
    WHERE m.media_url = 'chat-media-private:' || o.name AND m.deleted_at IS NULL
  )
ON CONFLICT (dedupe_key) DO NOTHING;

COMMIT;
