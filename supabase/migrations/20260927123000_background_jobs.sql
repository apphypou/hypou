CREATE TABLE public.background_jobs (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  kind text NOT NULL CHECK (kind IN ('moderation')),
  dedupe_key text NOT NULL UNIQUE,
  payload jsonb NOT NULL,
  status text NOT NULL DEFAULT 'queued' CHECK (status IN ('queued','running','done','failed')),
  attempts integer NOT NULL DEFAULT 0,
  available_at timestamptz NOT NULL DEFAULT now(),
  locked_until timestamptz,
  lock_token uuid,
  last_error text,
  created_at timestamptz NOT NULL DEFAULT now(),
  finished_at timestamptz
);
ALTER TABLE public.background_jobs ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.background_jobs FROM PUBLIC, anon, authenticated;
GRANT ALL ON public.background_jobs TO service_role;
CREATE POLICY "Service manages background jobs" ON public.background_jobs TO service_role USING (true) WITH CHECK (true);
CREATE INDEX background_jobs_pending_idx ON public.background_jobs (available_at,created_at) WHERE status IN ('queued','running');

CREATE OR REPLACE FUNCTION public.claim_background_jobs(p_limit integer DEFAULT 3)
RETURNS SETOF public.background_jobs LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE public.background_jobs SET status='failed', last_error='lease_expired', finished_at=now()
    WHERE status='running' AND locked_until < now() AND attempts >= 5;
  RETURN QUERY
  WITH claimed AS (
    SELECT id FROM public.background_jobs
    WHERE attempts < 5 AND ((status='queued' AND available_at<=now()) OR (status='running' AND locked_until<now()))
    ORDER BY available_at,created_at FOR UPDATE SKIP LOCKED LIMIT LEAST(GREATEST(p_limit,1),3)
  ) UPDATE public.background_jobs j SET status='running', attempts=j.attempts+1,
    lock_token=gen_random_uuid(), locked_until=now()+interval '120 seconds'
    FROM claimed WHERE j.id=claimed.id RETURNING j.*;
END;
$$;
CREATE OR REPLACE FUNCTION public.finish_background_job(p_id uuid,p_token uuid,p_success boolean,p_error text DEFAULT NULL)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE public.background_jobs SET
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
-- Schedule the worker only after its deployment and Vault credentials exist.
-- See docs/operations/scaling.md. No production URL or secret is embedded here.
