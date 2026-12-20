BEGIN;

CREATE OR REPLACE FUNCTION public.dispatch_background_jobs()
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, extensions AS $$
DECLARE
  endpoint text;
  secret text;
BEGIN
  IF NOT EXISTS (
    WITH capacity AS (
      SELECT count(*) AS running,
             count(*) FILTER (WHERE kind IN ('media_cleanup', 'chat_media_cleanup')) AS cleanup_running
      FROM public.background_jobs
      WHERE status = 'running' AND locked_until > now()
    )
    SELECT 1
    FROM public.background_jobs j CROSS JOIN capacity c
    WHERE (j.status = 'running' AND j.locked_until < now() AND j.attempts >= 5)
      OR (
        c.running < 6 AND j.attempts < 5
        AND (c.cleanup_running < 2 OR j.kind NOT IN ('media_cleanup', 'chat_media_cleanup'))
        AND ((j.status = 'queued' AND j.available_at <= now())
          OR (j.status = 'running' AND j.locked_until < now()))
      )
  ) THEN RETURN; END IF;

  SELECT decrypted_secret INTO endpoint FROM vault.decrypted_secrets WHERE name = 'project_url' LIMIT 1;
  SELECT decrypted_secret INTO secret FROM vault.decrypted_secrets WHERE name = 'background_worker_secret' LIMIT 1;
  IF endpoint IS NULL OR secret IS NULL THEN RETURN; END IF;

  PERFORM net.http_post(
    url := endpoint || '/functions/v1/process-background-jobs',
    headers := jsonb_build_object('Content-Type', 'application/json', 'Authorization', 'Bearer ' || secret),
    body := '{}'::jsonb,
    timeout_milliseconds := 100000
  );
END;
$$;

COMMIT;
