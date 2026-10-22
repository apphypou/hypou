ALTER TABLE public.background_jobs DROP CONSTRAINT background_jobs_kind_check;
ALTER TABLE public.background_jobs ADD CONSTRAINT background_jobs_kind_check CHECK(kind IN ('moderation','wishlist','push','account_deletion'));
CREATE OR REPLACE FUNCTION public.enqueue_account_deletion(p_user_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(hashtextextended(p_user_id::text,0));
  -- Immediately stop writes through the existing suspension guard. Suspension
  -- and the cleanup request commit together; no client controls the target ID.
  INSERT INTO public.user_suspensions(user_id,reason)
  VALUES(p_user_id,'Exclusão de conta solicitada pelo titular')
  ON CONFLICT(user_id) DO UPDATE SET reason=EXCLUDED.reason,lifted_at=NULL,lifted_by=NULL;
  INSERT INTO public.background_jobs(kind,dedupe_key,payload)
  VALUES('account_deletion','account-deletion:' || p_user_id,jsonb_build_object('user_id',p_user_id))
  ON CONFLICT(dedupe_key) DO NOTHING;
END;
$$;
REVOKE ALL ON FUNCTION public.enqueue_account_deletion(uuid) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.enqueue_account_deletion(uuid) TO service_role;
