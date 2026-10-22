BEGIN; CREATE SCHEMA IF NOT EXISTS private; GRANT USAGE ON SCHEMA private TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION private.is_user_suspended(_user_id uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  SELECT EXISTS (
    SELECT 1
    FROM public.user_suspensions
    WHERE user_id = _user_id
      AND lifted_at IS NULL
  );
$function$;

REVOKE ALL ON FUNCTION private.is_user_suspended(_user_id uuid) FROM PUBLIC; GRANT EXECUTE ON FUNCTION private.is_user_suspended(_user_id uuid) TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION public.is_user_suspended(_user_id uuid) RETURNS boolean LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=public AS $$
 BEGIN
 IF current_user IN ('authenticated','anon') AND (auth.uid() IS NULL OR _user_id IS DISTINCT FROM auth.uid()) THEN RAISE EXCEPTION 'Forbidden'; END IF;
 RETURN private.is_user_suspended(_user_id); END; $$;

CREATE OR REPLACE FUNCTION private.has_role(_user_id uuid, _role app_role)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  SELECT EXISTS (
    SELECT 1 FROM public.user_roles
    WHERE user_id = _user_id AND role = _role
  ) AND (
    _role = 'user'::public.app_role
    OR auth.uid() IS NULL
    OR COALESCE(NULLIF(current_setting('request.jwt.claims', true), '')::jsonb ->> 'aal', '') = 'aal2'
  );
$function$;

REVOKE ALL ON FUNCTION private.has_role(_user_id uuid, _role public.app_role) FROM PUBLIC; GRANT EXECUTE ON FUNCTION private.has_role(_user_id uuid, _role public.app_role) TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION public.has_role(_user_id uuid, _role public.app_role) RETURNS boolean LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=public AS $$
 BEGIN
 IF current_user IN ('authenticated','anon') AND (auth.uid() IS NULL OR _user_id IS DISTINCT FROM auth.uid()) THEN RAISE EXCEPTION 'Forbidden'; END IF;
 RETURN private.has_role(_user_id,_role); END; $$;

CREATE OR REPLACE FUNCTION private.is_staff(_user_id uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  SELECT private.has_role(_user_id, 'admin'::public.app_role)
      OR private.has_role(_user_id, 'moderator'::public.app_role);
$function$;

REVOKE ALL ON FUNCTION private.is_staff(_user_id uuid) FROM PUBLIC; GRANT EXECUTE ON FUNCTION private.is_staff(_user_id uuid) TO authenticated,anon,service_role;

CREATE OR REPLACE FUNCTION public.is_staff(_user_id uuid) RETURNS boolean LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=public AS $$
 BEGIN
 IF current_user IN ('authenticated','anon') AND (auth.uid() IS NULL OR _user_id IS DISTINCT FROM auth.uid()) THEN RAISE EXCEPTION 'Forbidden'; END IF;
 RETURN private.is_staff(_user_id); END; $$;


CREATE OR REPLACE FUNCTION private.users_blocked(a uuid,b uuid) RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=public AS $$
 SELECT EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=a AND blocked_id=b) OR (blocker_id=b AND blocked_id=a)); $$;
REVOKE ALL ON FUNCTION private.users_blocked(uuid,uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION private.users_blocked(uuid,uuid) TO authenticated,anon,service_role;
DROP POLICY "Anyone can view active items" ON public.items;
CREATE POLICY "Anyone can view active items" ON public.items FOR SELECT USING(user_id=auth.uid() OR (status='active' AND NOT private.users_blocked(auth.uid(),user_id)));
CREATE OR REPLACE VIEW public.public_profiles AS SELECT id,user_id,display_name,
 CASE WHEN avatar_url LIKE (SELECT rtrim(value,'/')||'/storage/v1/object/public/avatars/' FROM public.runtime_settings WHERE name='storage_public_origin') || '%' THEN avatar_url ELSE NULL END AS avatar_url,
 bio,location,created_at,updated_at,onboarding_completed FROM public.profile_directory
 WHERE NOT private.users_blocked(auth.uid(),user_id);

CREATE TABLE private.signup_limits (source text PRIMARY KEY,window_start timestamptz NOT NULL DEFAULT now(),attempts integer NOT NULL DEFAULT 0);
REVOKE ALL ON private.signup_limits FROM PUBLIC,anon,authenticated;
CREATE OR REPLACE FUNCTION private.limit_signup() RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE source_key text; hits integer;
BEGIN
 source_key:=coalesce(nullif(current_setting('request.headers',true),'')::jsonb->>'x-forwarded-for','local');
 source_key:=md5(split_part(source_key,',',1));
 INSERT INTO private.signup_limits(source,attempts) VALUES(source_key,1) ON CONFLICT(source) DO UPDATE
 SET attempts=CASE WHEN signup_limits.window_start<now()-interval '1 hour' THEN 1 ELSE signup_limits.attempts+1 END,
 window_start=CASE WHEN signup_limits.window_start<now()-interval '1 hour' THEN now() ELSE signup_limits.window_start END RETURNING attempts INTO hits;
 IF hits>10 THEN RAISE EXCEPTION 'signup_rate_limit'; END IF;
END; $$;
REVOKE ALL ON FUNCTION private.limit_signup() FROM PUBLIC,anon,authenticated;


CREATE OR REPLACE FUNCTION public.join_waitlist(p_email text, p_referred_by text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  _email text := lower(btrim(p_email));
  _referral text := NULLIF(lower(btrim(p_referred_by)), '');
BEGIN
  PERFORM private.limit_signup();
  IF _email IS NULL OR length(_email) NOT BETWEEN 3 AND 254
     OR _email !~ '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$'
     OR (_referral IS NOT NULL AND _referral !~ '^[a-f0-9]{12}$') THEN
    RAISE EXCEPTION 'invalid_waitlist_registration';
  END IF;
  PERFORM pg_advisory_xact_lock(hashtext('waitlist_position'));
  IF NOT EXISTS (SELECT 1 FROM public.waitlist WHERE lower(email) = _email) THEN
    INSERT INTO public.waitlist (email, position, referred_by)
    VALUES (_email, (SELECT COALESCE(max(position), 0) + 1 FROM public.waitlist), _referral);
  END IF;
  RETURN jsonb_build_object('accepted', true);
END;
$function$;

CREATE OR REPLACE FUNCTION public.register_beta_tester(p_name text, p_email text, p_platform text, p_privacy_accepted boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  _name text := btrim(p_name);
  _email text := lower(btrim(p_email));
  _platform text := lower(btrim(p_platform));
BEGIN
  PERFORM private.limit_signup();
  IF NOT p_privacy_accepted
     OR length(_name) NOT BETWEEN 2 AND 100
     OR length(_email) NOT BETWEEN 3 AND 254
     OR _email !~ '^[^[:space:]@]+@[^[:space:]@]+\.[^[:space:]@]+$'
     OR _platform NOT IN ('ios', 'android') THEN
    RAISE EXCEPTION 'invalid_beta_registration';
  END IF;
  INSERT INTO public.beta_testers (first_name, last_name, email, platform, privacy_accepted_at)
  VALUES (_name, NULL, _email, _platform, now())
  ON CONFLICT ((lower(email))) DO NOTHING;
END;
$function$;

COMMIT;