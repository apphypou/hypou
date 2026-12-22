BEGIN;

CREATE TABLE public.app_store_downloads (
  platform text NOT NULL CHECK (platform IN ('ios', 'android')),
  report_date date NOT NULL,
  first_time_downloads integer NOT NULL CHECK (first_time_downloads >= 0),
  PRIMARY KEY (platform, report_date)
);

ALTER TABLE public.app_store_downloads ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.app_store_downloads FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON public.app_store_downloads TO authenticated;
CREATE POLICY admin_store_downloads ON public.app_store_downloads
  FOR ALL TO authenticated
  USING (private.has_role((SELECT auth.uid()), 'admin'))
  WITH CHECK (private.has_role((SELECT auth.uid()), 'admin'));

CREATE FUNCTION public.admin_mobile_acquisition(p_days integer DEFAULT 30)
RETURNS TABLE(platform text, active_accounts bigint, new_accounts bigint,
  signups bigint, downloads bigint, download_days bigint)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  cutoff timestamptz;
  today date := (now() AT TIME ZONE 'America/Sao_Paulo')::date;
BEGIN
  IF NOT coalesce(private.has_role(auth.uid(), 'admin'), false) THEN
    RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501';
  END IF;
  IF p_days IS NULL OR p_days NOT IN (7,30,90) THEN
    RAISE EXCEPTION 'Invalid period' USING ERRCODE = '22023';
  END IF;
  cutoff := (today - (p_days - 1))::timestamp AT TIME ZONE 'America/Sao_Paulo';

  RETURN QUERY
  WITH platforms(p) AS (VALUES ('ios'), ('android'), ('web'), ('unknown')),
  opens AS (
    SELECT e.user_id,e.platform AS p,min(e.occurred_at) AS first_on_platform,max(e.occurred_at) AS last_open
    FROM public.product_events e
    WHERE e.event_name='app_opened' AND e.user_id IS NOT NULL AND e.platform IN ('ios','android','web')
    GROUP BY e.user_id,e.platform
  ),
  first_platform AS (
    SELECT DISTINCT ON (o.user_id) o.user_id,o.p,o.first_on_platform
    FROM opens o ORDER BY o.user_id,o.first_on_platform,o.p
  ),
  active AS (
    SELECT o.p,count(*) FILTER (WHERE o.last_open>=cutoff) AS accounts FROM opens o GROUP BY o.p
  ),
  first_opens AS (
    SELECT f.p,count(*) AS accounts FROM first_platform f WHERE f.first_on_platform>=cutoff GROUP BY f.p
  ),
  registrations AS (
    SELECT coalesce(f.p,'unknown') AS p,count(DISTINCT e.user_id) AS accounts
    FROM public.product_events e LEFT JOIN first_platform f ON f.user_id=e.user_id
    WHERE e.event_name='signup_completed' AND e.occurred_at>=cutoff
    GROUP BY coalesce(f.p,'unknown')
  ),
  store_reports AS (
    SELECT d.platform AS p,sum(d.first_time_downloads) AS total,count(*) AS days
    FROM public.app_store_downloads d WHERE d.report_date BETWEEN today-(p_days-1) AND today GROUP BY d.platform
  )
  SELECT p.p,coalesce(a.accounts,0),coalesce(f.accounts,0),coalesce(s.accounts,0),d.total,coalesce(d.days,0)
  FROM platforms p LEFT JOIN active a USING (p) LEFT JOIN first_opens f USING (p)
  LEFT JOIN registrations s USING (p) LEFT JOIN store_reports d USING (p);
END;
$$;
REVOKE ALL ON FUNCTION public.admin_mobile_acquisition(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_mobile_acquisition(integer) TO authenticated;

COMMIT;
