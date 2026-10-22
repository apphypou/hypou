CREATE EXTENSION IF NOT EXISTS pg_cron WITH SCHEMA pg_catalog;
CREATE EXTENSION IF NOT EXISTS pg_net WITH SCHEMA extensions;
CREATE OR REPLACE FUNCTION public.dispatch_background_jobs()
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, extensions AS $$
DECLARE endpoint text; secret text;
BEGIN
  IF NOT EXISTS(SELECT 1 FROM public.background_jobs WHERE
    (status='queued' AND available_at<=now()) OR (status='running' AND locked_until<now())) THEN RETURN; END IF;
  SELECT decrypted_secret INTO endpoint FROM vault.decrypted_secrets WHERE name='project_url' LIMIT 1;
  SELECT decrypted_secret INTO secret FROM vault.decrypted_secrets WHERE name='background_worker_secret' LIMIT 1;
  IF endpoint IS NULL OR secret IS NULL THEN RETURN; END IF;
  PERFORM net.http_post(url:=endpoint || '/functions/v1/process-background-jobs',
    headers:=jsonb_build_object('Content-Type','application/json','Authorization','Bearer ' || secret),
    body:='{}'::jsonb, timeout_milliseconds:=100000);
END;
$$;
REVOKE ALL ON FUNCTION public.dispatch_background_jobs() FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.dispatch_background_jobs() TO service_role;
SELECT cron.schedule('hypou-background-jobs','10 seconds','SELECT public.dispatch_background_jobs()');
-- Completed payloads have no operational purpose after the diagnostic window.
SELECT cron.schedule('hypou-background-jobs-retention','15 3 * * *',
  $cron$DELETE FROM public.background_jobs WHERE status='done' AND finished_at<now()-interval '7 days'$cron$);
