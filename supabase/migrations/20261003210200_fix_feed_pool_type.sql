-- Keep the JSON candidate pool explicitly typed for PostgreSQL lint.
CREATE OR REPLACE FUNCTION public.adaptive_feed(p_user_id uuid,p_filters jsonb DEFAULT '{}'::jsonb,
 p_limit integer DEFAULT 30,p_excluded uuid[] DEFAULT ARRAY[]::uuid[]) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path=public AS $$
DECLARE viewer public.profiles; radius integer; pool jsonb:='[]'::jsonb; result jsonb; count_items integer; count_owners integer;
 take integer:=least(greatest(coalesce(p_limit,30),1),100); bounds integer[]:=ARRAY[25,50,100,250,1000,20000];
 cats text[]; lo numeric; hi numeric;
BEGIN
 IF auth.uid() IS NULL OR auth.uid()<>p_user_id THEN RAISE EXCEPTION 'Unauthorized'; END IF;
 IF public.is_user_suspended(p_user_id) THEN RAISE EXCEPTION 'account_suspended'; END IF;
 IF cardinality(p_excluded)>2000 THEN RAISE EXCEPTION 'Limite da sessão atingido'; END IF;
 SELECT * INTO viewer FROM public.profiles WHERE user_id=p_user_id;
 SELECT coalesce(array_agg(value),ARRAY[]::text[]) INTO cats FROM jsonb_array_elements_text(coalesce(p_filters->'categories','[]'::jsonb));
 lo:=greatest(coalesce((p_filters->>'min')::numeric,0),0); hi:=(p_filters->>'max')::numeric;
 IF hi IS NOT NULL AND hi<lo THEN RAISE EXCEPTION 'Faixa de valores inválida'; END IF;
 IF viewer.latitude IS NULL OR viewer.longitude IS NULL THEN bounds:=ARRAY[20000]; END IF;
 FOREACH radius IN ARRAY bounds LOOP
  WITH eligible AS (
   SELECT i.id,i.user_id,i.created_at,coalesce(i.latitude,CASE WHEN lower(trim(i.location))=lower(trim(p.location)) THEN p.latitude END) AS lat,
    coalesce(i.longitude,CASE WHEN lower(trim(i.location))=lower(trim(p.location)) THEN p.longitude END) AS lng
   FROM public.items i LEFT JOIN public.profiles p ON p.user_id=i.user_id
   WHERE i.status='active' AND i.user_id<>p_user_id AND NOT(i.id=ANY(coalesce(p_excluded,ARRAY[]::uuid[])))
    AND (radius=20000
     OR (i.latitude BETWEEN viewer.latitude-radius/111.0 AND viewer.latitude+radius/111.0)
     OR (i.latitude IS NULL AND p.latitude BETWEEN viewer.latitude-radius/111.0 AND viewer.latitude+radius/111.0
      AND lower(trim(i.location))=lower(trim(p.location))))
    AND i.market_value>=lo AND (hi IS NULL OR i.market_value<=hi) AND (cardinality(cats)=0 OR i.category=ANY(cats))
    AND EXISTS(SELECT 1 FROM public.item_images im WHERE im.item_id=i.id)
    AND NOT EXISTS(SELECT 1 FROM public.blocked_users b WHERE (b.blocker_id=p_user_id AND b.blocked_id=i.user_id) OR (b.blocker_id=i.user_id AND b.blocked_id=p_user_id))
    AND NOT EXISTS(SELECT 1 FROM public.user_suspensions s WHERE s.user_id=i.user_id AND s.lifted_at IS NULL)
    AND NOT EXISTS(SELECT 1 FROM public.trade_item_reservations r WHERE r.item_id=i.id)
    AND NOT EXISTS(SELECT 1 FROM public.matches m WHERE m.status='accepted' AND
      (m.item_a_id=i.id OR m.item_b_id=i.id OR EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=i.id)))
    AND (coalesce((p_filters->>'revisit')::boolean,false) OR NOT EXISTS(SELECT 1 FROM public.swipes s WHERE s.swiper_id=p_user_id AND s.item_id=i.id AND s.created_at>now()-interval '7 days'))
  ), nearby AS (
   SELECT e.*,CASE WHEN viewer.latitude IS NOT NULL AND lat IS NOT NULL THEN
    6371*acos(least(1.0,greatest(-1.0,cos(radians(viewer.latitude))*cos(radians(lat))*cos(radians(lng-viewer.longitude))+sin(radians(viewer.latitude))*sin(radians(lat))))) END AS distance
   FROM eligible e WHERE radius=20000 OR (lat BETWEEN viewer.latitude-radius/111.0 AND viewer.latitude+radius/111.0
    AND abs(lng-viewer.longitude)<=least(180.0,radius/(111.0*greatest(abs(cos(radians(viewer.latitude))),0.01))))
  ), sample AS (
   SELECT * FROM nearby WHERE radius=20000 OR distance<=radius
   -- ponytail: rank at most 600 candidates per page; increase or replace with
   -- indexed preference candidate pools if older desired items lose exposure.
   -- Distance precedes recency even on a sparse global feed.
   ORDER BY CASE WHEN distance<=25 THEN 0 WHEN distance<=50 THEN 1 WHEN distance<=100 THEN 2 WHEN distance<=250 THEN 3 WHEN distance<=1000 THEN 4 ELSE 5 END,
    created_at DESC,id DESC LIMIT 600
  ) SELECT coalesce(jsonb_agg(to_jsonb(sample)),'[]'::jsonb),count(*)::integer,count(DISTINCT user_id)::integer
    INTO pool,count_items,count_owners FROM sample;
  EXIT WHEN count_items>=take+1 AND count_owners>=least(take,20);
 END LOOP;
 WITH candidates AS (
  SELECT i.*,s.distance,
   CASE WHEN s.distance<=25 THEN 0 WHEN s.distance<=50 THEN 1 WHEN s.distance<=100 THEN 2 WHEN s.distance<=250 THEN 3 WHEN s.distance<=1000 THEN 4 ELSE 5 END AS geo_tier,
   CASE WHEN EXISTS(SELECT 1 FROM public.wishlist_items w WHERE w.user_id=p_user_id AND w.is_active
    AND (w.category IS NULL OR w.category=i.category) AND
    public.normalize_wishlist_text(i.name||' '||coalesce(i.description,'')) LIKE '%'||public.normalize_wishlist_text(w.name)||'%'
    AND (w.brand_model IS NULL OR public.normalize_wishlist_text(i.name||' '||coalesce(i.description,'')) LIKE '%'||public.normalize_wishlist_text(w.brand_model)||'%')) THEN 2
    WHEN EXISTS(SELECT 1 FROM public.user_categories uc WHERE uc.user_id=p_user_id AND uc.category=i.category) THEN 1 ELSE 0 END AS preference
  FROM jsonb_to_recordset(pool) AS s(id uuid,distance double precision) JOIN public.items i ON i.id=s.id
 ), compatible AS (
  SELECT c.*,best.id AS matched_item_id,best.name AS matched_item_name,best.total AS matched_items_count,img.image_url AS matched_item_image
  FROM candidates c LEFT JOIN LATERAL (
   SELECT o.id,o.name,count(*) OVER() AS total FROM public.items o
   WHERE o.user_id=p_user_id AND o.status='active'
    AND o.market_value>=floor(c.market_value*(1-coalesce(c.margin_down,0)/100.0))
    AND o.market_value<=c.market_value*(1+coalesce(c.margin_up,0)/100.0)
    AND NOT EXISTS(SELECT 1 FROM public.trade_item_reservations r WHERE r.item_id=o.id)
    AND NOT EXISTS(SELECT 1 FROM public.matches m WHERE m.status='accepted' AND (m.item_a_id=o.id OR m.item_b_id=o.id OR EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=o.id)))
   ORDER BY abs(o.market_value-c.market_value),o.id LIMIT 1
  ) best ON true
  LEFT JOIN LATERAL (SELECT im.image_url FROM public.item_images im WHERE im.item_id=best.id ORDER BY im.position,im.id LIMIT 1) img ON true
 ), diverse AS (
  SELECT c.*,row_number() OVER(PARTITION BY user_id ORDER BY geo_tier,preference DESC,(matched_item_id IS NOT NULL) DESC,created_at DESC,id DESC) AS owner_rank FROM compatible c
 ), ranked AS (
  SELECT * FROM diverse ORDER BY geo_tier,owner_rank,preference DESC,(matched_item_id IS NOT NULL) DESC,created_at DESC,id DESC LIMIT take
 ) SELECT coalesce(jsonb_agg((to_jsonb(r)-'latitude'-'longitude'-'geo_tier'-'preference'-'owner_rank'-'distance')||
    jsonb_build_object('distance_km',round(r.distance::numeric,1),'matched_items_count',coalesce(r.matched_items_count,0),'relevance_score',r.preference)), '[]'::jsonb) INTO result FROM ranked r;
 RETURN jsonb_build_object('items',result,'expanded',radius>25,'radius_km',CASE WHEN radius=20000 THEN NULL ELSE radius END,
  'location_known',viewer.latitude IS NOT NULL AND viewer.longitude IS NOT NULL,'has_more',count_items>take);
END; $$;
