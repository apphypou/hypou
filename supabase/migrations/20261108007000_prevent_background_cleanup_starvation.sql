BEGIN;

CREATE OR REPLACE FUNCTION public.claim_background_jobs(p_limit integer DEFAULT 3)
RETURNS SETOF public.background_jobs
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public
AS $$
DECLARE
  batch_limit integer;
  cleanup_slots integer;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('background-jobs-claim', 0));

  SELECT LEAST(GREATEST(p_limit, 1), 3, GREATEST(0, 6 - count(*)::integer)),
         GREATEST(0, 2 - count(*) FILTER (WHERE kind IN ('media_cleanup', 'chat_media_cleanup'))::integer)
  INTO batch_limit, cleanup_slots
  FROM public.background_jobs
  WHERE status = 'running' AND locked_until > now();

  UPDATE public.background_jobs
  SET status = 'failed', last_error = 'lease_expired', finished_at = now()
  WHERE status = 'running' AND locked_until < now() AND attempts >= 5;

  RETURN QUERY
  WITH reserved_cleanup AS (
    SELECT id FROM public.background_jobs
    WHERE kind IN ('media_cleanup', 'chat_media_cleanup') AND attempts < 5
      AND ((status = 'queued' AND available_at <= now()) OR (status = 'running' AND locked_until < now()))
    ORDER BY available_at, created_at FOR UPDATE SKIP LOCKED
    LIMIT CASE WHEN cleanup_slots = 2 AND batch_limit > 0 AND p_limit > 1 THEN 1 ELSE 0 END
  ), foreground AS (
    SELECT id FROM public.background_jobs
    WHERE kind NOT IN ('media_cleanup', 'chat_media_cleanup') AND attempts < 5
      AND ((status = 'queued' AND available_at <= now()) OR (status = 'running' AND locked_until < now()))
    ORDER BY available_at, created_at FOR UPDATE SKIP LOCKED
    LIMIT batch_limit - (SELECT count(*)::integer FROM reserved_cleanup)
  ), cleanup AS (
    SELECT id FROM public.background_jobs
    WHERE kind IN ('media_cleanup', 'chat_media_cleanup') AND attempts < 5
      AND id NOT IN (SELECT id FROM reserved_cleanup)
      AND ((status = 'queued' AND available_at <= now()) OR (status = 'running' AND locked_until < now()))
    ORDER BY available_at, created_at FOR UPDATE SKIP LOCKED
    LIMIT LEAST(cleanup_slots, batch_limit - (SELECT count(*)::integer FROM foreground))
      - (SELECT count(*)::integer FROM reserved_cleanup)
  ), claimed AS (
    SELECT id FROM reserved_cleanup
    UNION ALL
    SELECT id FROM foreground
    UNION ALL
    SELECT id FROM cleanup
  )
  UPDATE public.background_jobs j
  SET status = 'running', attempts = j.attempts + 1,
      lock_token = gen_random_uuid(), locked_until = now() + interval '300 seconds'
  FROM claimed WHERE j.id = claimed.id RETURNING j.*;
END;
$$;

COMMIT;
