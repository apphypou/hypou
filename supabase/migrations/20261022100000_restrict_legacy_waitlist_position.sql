BEGIN;
REVOKE ALL ON FUNCTION public.get_waitlist_position() FROM PUBLIC, anon, authenticated;
COMMIT;
