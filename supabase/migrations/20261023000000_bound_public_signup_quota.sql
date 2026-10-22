-- A global ceiling also bounds callers that rotate or forge forwarded IP headers.
CREATE OR REPLACE FUNCTION private.limit_signup() RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE source_key text; address text; hits integer;
BEGIN
 address:=coalesce(nullif(current_setting('request.headers',true),'')::jsonb->>'x-forwarded-for','local');
 FOREACH source_key IN ARRAY ARRAY['global',md5(split_part(address,',',1))] LOOP
  INSERT INTO private.signup_limits(source,attempts) VALUES(source_key,1) ON CONFLICT(source) DO UPDATE
  SET attempts=CASE WHEN signup_limits.window_start<now()-interval '1 hour' THEN 1 ELSE signup_limits.attempts+1 END,
  window_start=CASE WHEN signup_limits.window_start<now()-interval '1 hour' THEN now() ELSE signup_limits.window_start END
  RETURNING attempts INTO hits;
  IF hits>(CASE WHEN source_key='global' THEN 1000 ELSE 10 END) THEN RAISE EXCEPTION 'signup_rate_limit'; END IF;
 END LOOP;
END; $$;
