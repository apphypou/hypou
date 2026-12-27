BEGIN;
SET LOCAL search_path TO pg_catalog,public;
SET LOCAL statement_timeout='7s';
SET LOCAL lock_timeout='2s';
DO $check$ BEGIN
 IF NOT (current_user='supabase_admin' AND current_database()='postgres' AND
  current_setting('server_version_num')='170012' AND to_regclass('public.profiles') IS NULL AND
  to_regprocedure('public.handle_new_user()') IS NULL AND
  NOT EXISTS(SELECT FROM auth.users) AND NOT EXISTS(SELECT FROM auth.identities) AND
  NOT EXISTS(SELECT FROM pg_trigger WHERE tgrelid='auth.users'::regclass AND tgname='on_auth_user_created'))
 THEN RAISE EXCEPTION 'fixture projection precondition'; END IF;
END $check$;
