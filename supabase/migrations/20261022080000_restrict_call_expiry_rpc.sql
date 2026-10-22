BEGIN;
REVOKE ALL ON FUNCTION public.expire_ringing_calls() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.expire_ringing_calls() TO service_role;
COMMIT;
