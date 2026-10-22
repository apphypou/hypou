-- Bound aggregate concurrency across overlapping scheduled invocations.
CREATE OR REPLACE FUNCTION public.claim_background_jobs(p_limit integer DEFAULT 3)
RETURNS SETOF public.background_jobs LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE free_slots integer;
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended('background-jobs-claim',0));
  SELECT GREATEST(0,6-count(*)::integer) INTO free_slots FROM public.background_jobs WHERE status='running' AND locked_until>now();
  UPDATE public.background_jobs SET status='failed', last_error='lease_expired', finished_at=now()
    WHERE status='running' AND locked_until < now() AND attempts >= 5;
  RETURN QUERY
  WITH claimed AS (
    SELECT id FROM public.background_jobs
    WHERE attempts < 5 AND ((status='queued' AND available_at<=now()) OR (status='running' AND locked_until<now()))
    ORDER BY available_at,created_at FOR UPDATE SKIP LOCKED LIMIT LEAST(GREATEST(p_limit,1),3,free_slots)
  ) UPDATE public.background_jobs j SET status='running', attempts=j.attempts+1,
    lock_token=gen_random_uuid(), locked_until=now()+interval '300 seconds'
    FROM claimed WHERE j.id=claimed.id RETURNING j.*;
END;
$$;
CREATE OR REPLACE FUNCTION public.finish_background_job(p_id uuid,p_token uuid,p_success boolean,p_error text DEFAULT NULL)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE public.background_jobs SET
    payload=CASE WHEN p_success AND kind='account_deletion' THEN '{}'::jsonb ELSE payload END,
    dedupe_key=CASE WHEN p_success AND kind='account_deletion' THEN 'deleted-account:' || id ELSE dedupe_key END,
    status=CASE WHEN p_success THEN 'done' WHEN attempts>=5 THEN 'failed' ELSE 'queued' END,
    available_at=now()+make_interval(secs=>LEAST(900,15*power(2,attempts)::integer)),
    finished_at=CASE WHEN p_success OR attempts>=5 THEN now() ELSE NULL END,
    last_error=CASE WHEN p_success THEN NULL ELSE left(p_error,120) END,
    locked_until=NULL,lock_token=NULL
    WHERE id=p_id AND lock_token=p_token AND status='running';
  RETURN FOUND;
END;
$$;
REVOKE ALL ON FUNCTION public.claim_background_jobs(integer) FROM PUBLIC,anon,authenticated;
REVOKE ALL ON FUNCTION public.finish_background_job(uuid,uuid,boolean,text) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.claim_background_jobs(integer) TO service_role;
GRANT EXECUTE ON FUNCTION public.finish_background_job(uuid,uuid,boolean,text) TO service_role;
