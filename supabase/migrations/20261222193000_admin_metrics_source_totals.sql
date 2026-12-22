BEGIN;

CREATE FUNCTION public.admin_metrics_snapshot(
  p_days integer DEFAULT 30, p_start date DEFAULT NULL, p_end date DEFAULT NULL
)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  tz constant text := 'America/Sao_Paulo';
  today date := (now() AT TIME ZONE tz)::date;
  start_day date;
  end_day date;
  first_at timestamptz;
  end_at timestamptz;
  previous_at timestamptz;
  days integer;
  result jsonb;
BEGIN
  IF NOT coalesce(public.is_staff(auth.uid()), false) THEN
    RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501';
  END IF;
  IF p_days IS NULL OR p_days NOT IN (7,30,90)
    OR (p_start IS NULL) <> (p_end IS NULL)
    OR p_start > p_end OR p_end > today OR p_end - p_start >= 365 THEN
    RAISE EXCEPTION 'Invalid period' USING ERRCODE = '22023';
  END IF;
  end_day := coalesce(p_end, today);
  start_day := coalesce(p_start, end_day - (p_days - 1));
  days := end_day - start_day + 1;
  first_at := start_day::timestamp AT TIME ZONE tz;
  end_at := least((end_day+1)::timestamp AT TIME ZONE tz, now());
  previous_at := (start_day-days)::timestamp AT TIME ZONE tz;

  WITH
    dates AS (SELECT start_day + d AS day FROM generate_series(0,days-1) AS d),
    registrations AS (
      SELECT user_id, created_at FROM public.profiles WHERE created_at>=first_at AND created_at<end_at
    ),
    reg_days AS (
      SELECT (created_at AT TIME ZONE tz)::date AS day,count(*) AS count FROM registrations GROUP BY 1
    ),
    offers AS (
      SELECT * FROM public.matches WHERE created_at>=first_at AND created_at<end_at
    ),
    offer_people AS (
      SELECT user_a_id AS user_id FROM offers UNION SELECT user_b_id FROM offers
    ),
    offer_days AS (
      SELECT (created_at AT TIME ZONE tz)::date AS day,count(*) AS count FROM offers GROUP BY 1
    ),
    trade_totals AS (
      SELECT count(*) AS total,
        count(*) FILTER (WHERE status IN ('proposal','accepted')) AS open,
        count(*) FILTER (WHERE status IN ('accepted','completed')) AS progressed,
        count(*) FILTER (WHERE status='completed') AS completed,
        count(*) FILTER (WHERE status IN ('completed','cancelled','rejected')) AS closed
      FROM offers
    ),
    active_items AS (
      SELECT category, nullif(btrim(location),'') AS city FROM public.items
      WHERE status='active' AND deleted_at IS NULL AND available_quantity>0
    ),
    item_authors AS (
      SELECT DISTINCT user_id FROM public.items WHERE created_at>=first_at AND created_at<end_at
    ),
    lifetime_authors AS (
      SELECT DISTINCT p.user_id FROM public.profiles p
      WHERE EXISTS(SELECT 1 FROM public.items i WHERE i.user_id=p.user_id)
    ),
    waitlist_days AS (
      SELECT (created_at AT TIME ZONE tz)::date AS day,count(*) AS count
      FROM public.waitlist WHERE created_at>=first_at AND created_at<end_at GROUP BY 1
    ),
    events AS (
      SELECT * FROM public.product_events WHERE occurred_at>=first_at AND occurred_at<end_at
    ),
    session_events AS (
      SELECT DISTINCT user_id FROM public.product_events
      WHERE occurred_at>=end_at-interval '90 days' AND occurred_at<end_at
        AND event_name IN ('session_started','app_opened') AND user_id IS NOT NULL
    ),
    engagement AS (
      SELECT
        count(DISTINCT user_id) FILTER (WHERE occurred_at>=end_at-interval '1 day') AS dau,
        count(DISTINCT user_id) FILTER (WHERE occurred_at>=end_at-interval '7 days') AS wau,
        count(DISTINCT user_id) FILTER (WHERE occurred_at>=end_at-interval '30 days') AS mau,
        count(DISTINCT (user_id,session_id)) FILTER (
          WHERE occurred_at>=end_at-interval '30 days' AND session_id IS NOT NULL
        ) AS sessions,
        count(DISTINCT user_id) FILTER (
          WHERE occurred_at>=end_at-interval '30 days' AND session_id IS NOT NULL
        ) AS session_users
      FROM public.product_events WHERE occurred_at>=end_at-interval '30 days' AND occurred_at<end_at
        AND event_name IN ('session_started','app_opened') AND user_id IS NOT NULL
    ),
    cohort AS (
      SELECT p.user_id,
        EXISTS(SELECT 1 FROM public.items i WHERE i.user_id=p.user_id AND i.created_at>=p.created_at AND i.created_at<end_at) AS made_item,
        EXISTS(SELECT 1 FROM offers m WHERE m.user_a_id=p.user_id AND m.created_at>=p.created_at) AS started,
        EXISTS(
          SELECT 1 FROM offers m JOIN public.product_events e ON e.properties->>'match_id'=m.id::text
          WHERE m.user_a_id=p.user_id AND m.created_at>=p.created_at AND m.status='completed'
            AND e.event_name='trade_completed' AND e.occurred_at>=m.created_at AND e.occurred_at<end_at
        ) AS completed
      FROM registrations p
    ),
    cohort_totals AS (
      SELECT count(*) AS signups, count(*) FILTER (WHERE made_item) AS items,
        count(*) FILTER (WHERE made_item AND started) AS started,
        count(*) FILTER (WHERE made_item AND started AND completed) AS completed
      FROM cohort
    ),
    retention AS (
      SELECT n, CASE WHEN count(p.user_id)>0 THEN
        round(100.0 * count(p.user_id) FILTER (WHERE EXISTS(
          SELECT 1 FROM public.product_events e
          WHERE e.user_id=p.user_id AND e.event_name IN ('session_started','app_opened')
            AND e.occurred_at>=p.created_at+make_interval(days=>n)
            AND e.occurred_at<p.created_at+make_interval(days=>n+1)
        )) / count(p.user_id)) END AS rate
      FROM (VALUES (7),(30),(90)) AS r(n)
      LEFT JOIN registrations p ON p.created_at+make_interval(days=>n+1)<=end_at
        AND p.created_at+make_interval(days=>n)>=coalesce((
          SELECT min(e.occurred_at) FROM public.product_events e WHERE e.event_name IN ('session_started','app_opened')
        ),'infinity'::timestamptz)
      GROUP BY n
    ),
    sources AS (
      SELECT btrim(a.source) AS name,count(*) AS value FROM public.acquisition_attribution a
      JOIN registrations p ON p.user_id=a.user_id WHERE nullif(btrim(a.source),'') IS NOT NULL GROUP BY 1
    ),
    amounts AS (
      SELECT sum(amount_cents) AS spend FROM public.marketing_spend
      WHERE currency='BRL' AND period_start>=start_day AND period_end<=end_day
    ),
    ratings AS (
      SELECT avg(score) AS average,count(*) AS total FROM public.ratings WHERE created_at>=first_at AND created_at<end_at
    ),
    nps AS (
      SELECT count(*) AS total,count(*) FILTER (WHERE score>=9) AS promoters,count(*) FILTER (WHERE score<=6) AS detractors
      FROM public.nps_responses WHERE created_at>=first_at AND created_at<end_at
    )
  SELECT jsonb_build_object(
    'meta',jsonb_build_object('periodDays',days,'periodStart',first_at,'periodEnd',end_at,'updatedAt',now(),
      'comparison',jsonb_build_object(
        'signupsDelta',c.signups-(SELECT count(*) FROM public.profiles WHERE created_at>=previous_at AND created_at<first_at),
        'matchesDelta',t.total-(SELECT count(*) FROM public.matches WHERE created_at>=previous_at AND created_at<first_at))),
    'kpis',jsonb_build_object(
      'totalUsers',(SELECT count(*) FROM public.profiles),'activeItems',(SELECT count(*) FROM active_items),
      'totalMatches',t.total,'totalMessages',(SELECT count(*) FROM public.messages WHERE deleted_at IS NULL),
      'swipesToday',(SELECT count(*) FROM public.swipes WHERE created_at>=today::timestamp AT TIME ZONE tz),
      'pendingReports',(SELECT count(*) FROM public.reports WHERE status='pending'),'waitlistCount',(SELECT count(*) FROM public.waitlist),
      'activationRate',coalesce(round(100.0*(SELECT count(*) FROM lifetime_authors)/nullif((SELECT count(*) FROM public.profiles),0)),0),
      'completionRate',coalesce(round(100.0*t.completed/nullif(t.closed,0)),0),'averageRating',ra.average),
    'validation',jsonb_build_object(
      'acquisition',jsonb_build_object('signups',c.signups,'attributedUsers',coalesce((SELECT sum(value) FROM sources),0),
        'sourceConfigured',EXISTS(SELECT 1 FROM sources),'cpaCents',round(am.spend::numeric/nullif(c.signups,0))),
      'activation',jsonb_build_object('firstItem',(SELECT count(*) FROM item_authors),
        'firstSearch',(SELECT count(DISTINCT user_id) FROM events WHERE event_name='search_performed'),
        'firstTrade',(SELECT count(*) FROM offer_people),
        'activated',(SELECT count(*) FROM (SELECT user_id FROM item_authors UNION SELECT user_id FROM offer_people) a)),
      'engagement',jsonb_build_object('dau',e.dau,'wau',e.wau,'mau',e.mau,'active90d',(SELECT count(*) FROM session_events),
        'interactions',(SELECT count(*) FROM events),'accessFrequency',round(e.sessions::numeric/nullif(e.session_users,0),1)),
      'liquidity',jsonb_build_object('itemsPublished',(SELECT count(*) FROM active_items),'tradesOpen',t.open,
        'tradesProgressed',t.progressed,'completedTrades',t.completed,'progressRate',coalesce(round(100.0*t.progressed/nullif(t.total,0)),0)),
      'retention',jsonb_build_object('d7',(SELECT rate FROM retention WHERE n=7),'d30',(SELECT rate FROM retention WHERE n=30),
        'd90',(SELECT rate FROM retention WHERE n=90),'configured',EXISTS(SELECT 1 FROM session_events)),
      'satisfaction',jsonb_build_object('averageRating',ra.average,'ratingsCount',ra.total,
        'nps',round(100.0*(n.promoters-n.detractors)/nullif(n.total,0)),'npsResponses',n.total,'npsPromoters',n.promoters),
      'monetization',jsonb_build_object('configured',false,'paidUsers',NULL,'arpuCents',NULL,'mrrCents',NULL,'ltvCents',NULL)),
    'funnel',to_jsonb(c),
    'charts',jsonb_build_object(
      'usersByDay',(SELECT jsonb_agg(jsonb_build_object('date',d.day,'count',coalesce(k.count,0)) ORDER BY d.day) FROM dates d LEFT JOIN reg_days k USING(day)),
      'matchesByDay',(SELECT jsonb_agg(jsonb_build_object('date',d.day,'count',coalesce(k.count,0)) ORDER BY d.day) FROM dates d LEFT JOIN offer_days k USING(day)),
      'waitlistByDay',(SELECT jsonb_agg(jsonb_build_object('date',d.day,'count',coalesce(k.count,0)) ORDER BY d.day) FROM dates d LEFT JOIN waitlist_days k USING(day)),
      'itemsByCategory',(SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]') FROM (SELECT category AS name,count(*) AS value FROM active_items GROUP BY 1 ORDER BY 2 DESC,1) x),
      'liquidityByCity',(SELECT coalesce(jsonb_agg(to_jsonb(x)),'[]') FROM (SELECT city AS name,count(*) AS value FROM active_items WHERE city IS NOT NULL GROUP BY 1 ORDER BY 2 DESC,1 LIMIT 8) x),
      'acquisitionSources',(SELECT coalesce(jsonb_agg(to_jsonb(s) ORDER BY s.value DESC,s.name),'[]') FROM sources s)),
    'activity',(SELECT coalesce(jsonb_agg(jsonb_build_object('name',x.event_name,'occurredAt',x.occurred_at,'platform',x.platform) ORDER BY x.occurred_at DESC),'[]')
      FROM (SELECT event_name,occurred_at,platform FROM events ORDER BY occurred_at DESC LIMIT 12) x)
  ) INTO result FROM trade_totals t CROSS JOIN engagement e CROSS JOIN cohort_totals c
    CROSS JOIN amounts am CROSS JOIN ratings ra CROSS JOIN nps n;
  RETURN result;
END;
$$;

REVOKE ALL ON FUNCTION public.admin_metrics_snapshot(integer,date,date) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.admin_metrics_snapshot(integer,date,date) TO authenticated;

CREATE FUNCTION public.admin_uptime_summary()
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  today date := (now() AT TIME ZONE 'America/Sao_Paulo')::date;
  result jsonb;
BEGIN
  IF NOT coalesce(public.is_staff(auth.uid()), false) THEN
    RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501';
  END IF;
  WITH recent AS (
    SELECT component,status,latency_ms,checked_at,(checked_at AT TIME ZONE 'America/Sao_Paulo')::date AS day
    FROM public.uptime_checks
    WHERE checked_at >= (today-89)::timestamp AT TIME ZONE 'America/Sao_Paulo'
  ),
  daily AS (
    SELECT component,day,bool_and(status='operational') AS healthy FROM recent GROUP BY 1,2
  ),
  totals AS (
    SELECT component,count(*) FILTER (WHERE day>=today-29) AS checks,
      count(*) FILTER (WHERE day>=today-29 AND status='operational') AS healthy
    FROM recent GROUP BY 1
  ),
  latest AS (
    SELECT DISTINCT ON (component) component,status,latency_ms,checked_at FROM recent
    ORDER BY component,checked_at DESC
  )
  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'component',t.component,'status',l.status,'latencyMs',l.latency_ms,'checkedAt',l.checked_at,
    'checks30d',t.checks,'operational30d',t.healthy,
    'days',(SELECT jsonb_agg(CASE WHEN a.healthy THEN 'operational' WHEN a.healthy=false THEN 'degraded' ELSE 'unknown' END ORDER BY d)
      FROM generate_series(0,89) AS d LEFT JOIN daily a ON a.component=t.component AND a.day=today-89+d)
  ) ORDER BY t.component),'[]') INTO result FROM totals t JOIN latest l USING(component);
  RETURN result;
END;
$$;
REVOKE ALL ON FUNCTION public.admin_uptime_summary() FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.admin_uptime_summary() TO authenticated;
CREATE OR REPLACE FUNCTION public.enforce_item_moderation_status()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO 'public'
AS $function$
declare
  content_changed boolean := false;
begin
  if auth.role() = 'service_role' then
    return new;
  end if;

  if tg_op = 'INSERT' then
    NEW.status := 'pending_moderation';
    new.moderation_reason := null;
    new.moderation_reason_code := null;
    new.moderation_model := null;
    new.moderated_at := null;
    return new;
  end if;

  new.moderation_reason := old.moderation_reason;
  new.moderation_reason_code := old.moderation_reason_code;
  new.moderation_model := old.moderation_model;
  new.moderated_at := old.moderated_at;

  content_changed := row(
    new.name, new.description, new.category, new.condition, new.market_value,
    new.location, new.margin_up, new.margin_down
  ) is distinct from row(
    old.name, old.description, old.category, old.condition, old.market_value,
    old.location, old.margin_up, old.margin_down
  );

  -- The staff RPC changes visibility only. Content edits still go to moderation.
  if current_user = 'postgres' and not content_changed
     and old.status = 'inactive' and new.status = 'active'
     and old.deleted_at is null and public.is_staff(auth.uid()) then
    return new;
  end if;

  if old.status = 'inactive' and old.stock_quantity = 0 and new.stock_quantity > 0 and new.status = 'pending_moderation' then
    new.status := 'pending_moderation';
  elsif old.status in ('inactive', 'completed', 'deleted') and
     new.status in ('active', 'rejected', 'pending_moderation') then
    new.status := old.status;
  elsif new.status in ('active', 'rejected') and
     (new.status is distinct from old.status or content_changed) then
    new.status := 'pending_moderation';
  elsif content_changed and old.status in ('active', 'rejected', 'pending_moderation') then
    new.status := 'pending_moderation';
  end if;

  if new.status = 'pending_moderation' then
    new.moderation_reason := null;
    new.moderation_reason_code := null;
    new.moderation_model := null;
    new.moderated_at := null;
  end if;
  return new;
end;
$function$
;

CREATE FUNCTION public.admin_set_listing_visibility(p_item_id uuid,p_visible boolean)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  listing public.items%ROWTYPE;
  target text;
  saved text;
BEGIN
  IF NOT coalesce(public.is_staff(auth.uid()), false) THEN
    RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501';
  END IF;
  IF p_visible IS NULL THEN RAISE EXCEPTION 'Informe a visibilidade do anúncio'; END IF;
  SELECT * INTO listing FROM public.items WHERE id=p_item_id FOR UPDATE;
  IF NOT FOUND OR listing.deleted_at IS NOT NULL OR listing.status NOT IN ('active','inactive') THEN
    RAISE EXCEPTION 'Somente anúncios ativos ou pausados podem mudar de visibilidade.';
  END IF;
  IF p_visible AND listing.available_quantity<=0 THEN
    RAISE EXCEPTION 'O anúncio precisa ter estoque disponível para ser reativado.';
  END IF;
  IF p_visible AND public.is_user_suspended(listing.user_id) THEN
    RAISE EXCEPTION 'O titular do anúncio está suspenso.';
  END IF;
  target := CASE WHEN p_visible THEN 'active' ELSE 'inactive' END;
  IF listing.status=target THEN RETURN target; END IF;
  UPDATE public.items SET status=target WHERE id=p_item_id RETURNING status INTO saved;
  IF saved IS DISTINCT FROM target THEN RAISE EXCEPTION 'A alteração do anúncio não foi confirmada.'; END IF;
  RETURN saved;
END;
$$;
REVOKE ALL ON FUNCTION public.admin_set_listing_visibility(uuid,boolean) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.admin_set_listing_visibility(uuid,boolean) TO authenticated;


CREATE FUNCTION public.admin_save_incident(
  p_incident_id uuid, p_status text, p_message text, p_title text DEFAULT NULL, p_severity text DEFAULT NULL
)
RETURNS uuid LANGUAGE plpgsql SECURITY INVOKER SET search_path = '' AS $$
DECLARE
  actor uuid := auth.uid();
  incident_id uuid;
BEGIN
  IF NOT coalesce(public.has_role(actor, 'admin'), false) THEN
    RAISE EXCEPTION 'Forbidden' USING ERRCODE = '42501';
  END IF;
  IF p_status IS NULL OR p_status NOT IN ('investigating','identified','monitoring','resolved')
    OR coalesce(btrim(p_message),'')='' THEN
    RAISE EXCEPTION 'Informe o status e a mensagem do incidente.'
      USING ERRCODE = '22023';
  END IF;
  IF p_incident_id IS NULL THEN
    IF coalesce(btrim(p_title),'')='' OR p_severity IS NULL OR p_severity NOT IN ('minor','major','critical')
      OR p_status<>'investigating' THEN
      RAISE EXCEPTION 'Informe o título e a gravidade do incidente.' USING ERRCODE = '22023';
    END IF;
    INSERT INTO public.system_incidents(title,status,severity,created_by)
    VALUES (btrim(p_title),p_status,p_severity,actor)
    RETURNING id INTO incident_id;
  ELSE
    UPDATE public.system_incidents
    SET status=p_status,
      resolved_at=CASE WHEN p_status='resolved' THEN coalesce(resolved_at,now()) ELSE NULL END
    WHERE id=p_incident_id
    RETURNING id INTO incident_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'Incidente não encontrado.' USING ERRCODE = 'P0002'; END IF;
  END IF;
  INSERT INTO public.incident_updates(incident_id,status,message,created_by)
  VALUES (incident_id,p_status,btrim(p_message),actor);
  RETURN incident_id;
END;
$$;
REVOKE ALL ON FUNCTION public.admin_save_incident(uuid,text,text,text,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.admin_save_incident(uuid,text,text,text,text) TO authenticated;

COMMIT;
