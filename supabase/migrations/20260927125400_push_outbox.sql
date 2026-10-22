ALTER TABLE public.background_jobs DROP CONSTRAINT background_jobs_kind_check;
ALTER TABLE public.background_jobs ADD CONSTRAINT background_jobs_kind_check CHECK(kind IN ('moderation','wishlist','push'));
CREATE TABLE public.push_delivery_receipts (
  job_id uuid NOT NULL REFERENCES public.background_jobs(id) ON DELETE CASCADE,
  token_hash text NOT NULL,
  delivered_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY(job_id,token_hash)
);
ALTER TABLE public.push_delivery_receipts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.push_delivery_receipts FROM PUBLIC,anon,authenticated;
GRANT ALL ON public.push_delivery_receipts TO service_role;
CREATE POLICY "Service manages push receipts" ON public.push_delivery_receipts TO service_role USING(true) WITH CHECK(true);
CREATE OR REPLACE FUNCTION "public"."notify_push"("p_user" "uuid", "p_title" "text", "p_body" "text", "p_data" "jsonb" DEFAULT '{}'::"jsonb") RETURNS "void"
    LANGUAGE "plpgsql" SECURITY DEFINER
    SET "search_path" TO 'public', 'extensions'
    AS $$
declare
  _url text;
  _key text;
begin
  -- Calls need immediate delivery; other notifications can retry durably.
  if coalesce(p_data->>'type','') <> 'call' then
    insert into public.background_jobs(kind,dedupe_key,payload)
    values ('push','push:' || gen_random_uuid(),jsonb_build_object('user_id',p_user,'title',p_title,'body',p_body,'data',p_data));
    return;
  end if;
  begin
    select decrypted_secret into _url from vault.decrypted_secrets where name = 'project_url' limit 1;
    select decrypted_secret into _key from vault.decrypted_secrets where name = 'push_hook_secret' limit 1;
  exception when others then
    return;
  end;

  if _url is null or _key is null then
    return;
  end if;

  perform net.http_post(
    url := _url || '/functions/v1/send-push',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'Authorization', 'Bearer ' || _key
    ),
    body := jsonb_build_object(
      'user_id', p_user,
      'title', p_title,
      'body', p_body,
      'data', p_data
    )
  );
end;
$$;


