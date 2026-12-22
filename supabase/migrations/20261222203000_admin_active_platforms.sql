BEGIN;

CREATE FUNCTION public.admin_active_platforms(p_days integer DEFAULT 30, p_start date DEFAULT NULL, p_end date DEFAULT NULL)
RETURNS TABLE(platform text, accounts bigint)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  tz constant text := 'America/Sao_Paulo';
  today date := (now() AT TIME ZONE tz)::date;
  end_day date := coalesce(p_end, today);
  start_at timestamptz;
  end_at timestamptz;
BEGIN
  IF NOT coalesce(public.is_staff(auth.uid()), false) THEN
    RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501';
  END IF;
  IF p_days IS NULL OR p_days NOT IN (7,30,90)
    OR (p_start IS NULL) <> (p_end IS NULL)
    OR p_start > p_end OR p_end > today OR p_end - p_start >= 365 THEN
    RAISE EXCEPTION 'Invalid period' USING ERRCODE = '22023';
  END IF;
  start_at := coalesce(p_start, end_day - (p_days - 1))::timestamp AT TIME ZONE tz;
  end_at := least((end_day + 1)::timestamp AT TIME ZONE tz, now());

  RETURN QUERY
  SELECT mobile.platform, count(DISTINCT e.user_id)
  FROM (VALUES ('ios'), ('android')) AS mobile(platform)
  LEFT JOIN public.product_events e ON e.platform = mobile.platform
    AND e.event_name = 'app_opened' AND e.user_id IS NOT NULL
    AND e.occurred_at >= start_at AND e.occurred_at < end_at
  GROUP BY mobile.platform;
END;
$$;

REVOKE ALL ON FUNCTION public.admin_active_platforms(integer,date,date) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_active_platforms(integer,date,date) TO authenticated;

COMMIT;
