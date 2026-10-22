-- Locations belong to listings; owner coordinates are a fallback only when the
-- listing and profile name the same location. Unknown locations remain visible.
ALTER TABLE public.items ADD COLUMN latitude double precision, ADD COLUMN longitude double precision;
ALTER TABLE public.items ADD CONSTRAINT items_valid_coordinates CHECK (
 (latitude IS NULL AND longitude IS NULL) OR
 (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180 AND latitude IS NOT NULL AND longitude IS NOT NULL));
CREATE INDEX items_active_coordinates_idx ON public.items(latitude,longitude,created_at DESC) WHERE status='active';
CREATE INDEX items_active_owner_missing_coordinates_idx ON public.items(user_id,created_at DESC) WHERE status='active' AND latitude IS NULL;
CREATE INDEX profiles_coordinates_idx ON public.profiles(latitude,longitude);

CREATE TABLE IF NOT EXISTS public.trade_item_reservations (
 item_id uuid PRIMARY KEY REFERENCES public.items(id),
 match_id uuid NOT NULL REFERENCES public.matches(id) ON DELETE CASCADE
);
ALTER TABLE public.trade_item_reservations ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.trade_item_reservations FROM anon,authenticated;
CREATE POLICY "Participants read reserved items" ON public.trade_item_reservations
 FOR SELECT TO authenticated USING(public.is_match_participant(match_id));
GRANT SELECT ON public.trade_item_reservations TO authenticated;
CREATE INDEX trade_item_reservations_match_idx ON public.trade_item_reservations(match_id);
INSERT INTO public.trade_item_reservations(item_id,match_id)
SELECT DISTINCT ON (links.item_id) links.item_id,m.id
FROM public.matches m CROSS JOIN LATERAL (
 SELECT mi.item_id FROM public.match_items mi WHERE mi.match_id=m.id
 UNION SELECT m.item_a_id UNION SELECT m.item_b_id
) links WHERE m.status='accepted' AND links.item_id IS NOT NULL
ORDER BY links.item_id,m.created_at,m.id;

-- Historical overlapping negotiations retain their history; future acceptance
-- also checks those rows, so no conflicting legacy offer can reserve an item.
CREATE FUNCTION public.reserve_trade_items() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE listing record; offered bigint:=0; target public.items; all_ids uuid[];
BEGIN
 IF NEW.status='accepted' AND OLD.status IS DISTINCT FROM 'accepted' THEN
  SELECT array_agg(DISTINCT id ORDER BY id) INTO all_ids FROM (
   SELECT mi.item_id AS id FROM public.match_items mi WHERE mi.match_id=NEW.id
   UNION SELECT NEW.item_a_id UNION SELECT NEW.item_b_id
  ) ids WHERE id IS NOT NULL;
  FOR listing IN SELECT i.* FROM public.items i WHERE i.id=ANY(all_ids) ORDER BY i.id FOR UPDATE LOOP
   IF listing.status<>'active' THEN RAISE EXCEPTION 'Item indisponível. Atualize a proposta.'; END IF;
   IF EXISTS(SELECT 1 FROM public.matches m WHERE m.id<>NEW.id AND m.status='accepted' AND
    (m.item_a_id=listing.id OR m.item_b_id=listing.id OR EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=listing.id))) THEN
    RAISE EXCEPTION 'Item já comprometido em outra negociação';
   END IF;
   IF listing.id=NEW.item_b_id THEN target:=listing;
   ELSE
    IF listing.user_id<>NEW.user_a_id THEN RAISE EXCEPTION 'Item não pertence ao proponente'; END IF;
    offered:=offered+listing.market_value;
   END IF;
   INSERT INTO public.trade_item_reservations(item_id,match_id) VALUES(listing.id,NEW.id)
   ON CONFLICT(item_id) DO NOTHING;
   IF NOT EXISTS(SELECT 1 FROM public.trade_item_reservations r WHERE r.item_id=listing.id AND r.match_id=NEW.id) THEN
    RAISE EXCEPTION 'Item já comprometido em outra negociação';
   END IF;
  END LOOP;
  IF target.id IS NULL OR target.user_id<>NEW.user_b_id THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
  IF public.is_user_suspended(NEW.user_a_id) OR public.is_user_suspended(NEW.user_b_id)
   OR EXISTS(SELECT 1 FROM public.blocked_users b WHERE
    (b.blocker_id=NEW.user_a_id AND b.blocked_id=NEW.user_b_id) OR (b.blocker_id=NEW.user_b_id AND b.blocked_id=NEW.user_a_id)) THEN
    RAISE EXCEPTION 'Negociação indisponível para estes usuários';
  END IF;
  IF offered+COALESCE(NEW.cash_amount_cents,0)<floor(target.market_value*(1-coalesce(target.margin_down,0)/100.0)) THEN
   RAISE EXCEPTION 'Oferta abaixo do mínimo atual. Atualize a proposta.';
  END IF;
 ELSIF OLD.status='accepted' AND NEW.status IN ('cancelled','completed','rejected') THEN
  DELETE FROM public.trade_item_reservations WHERE match_id=NEW.id;
 END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER reserve_trade_items BEFORE UPDATE OF status ON public.matches FOR EACH ROW EXECUTE FUNCTION public.reserve_trade_items();
REVOKE ALL ON FUNCTION public.reserve_trade_items() FROM PUBLIC;

CREATE FUNCTION public.adaptive_feed(p_user_id uuid,p_filters jsonb DEFAULT '{}'::jsonb,
 p_limit integer DEFAULT 30,p_excluded uuid[] DEFAULT ARRAY[]::uuid[]) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path=public AS $$
DECLARE viewer public.profiles; radius integer; pool jsonb:='[]'; result jsonb; count_items integer; count_owners integer;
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
REVOKE ALL ON FUNCTION public.adaptive_feed(uuid,jsonb,integer,uuid[]) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.adaptive_feed(uuid,jsonb,integer,uuid[]) TO authenticated;

CREATE OR REPLACE FUNCTION public.create_proposal(
  p_my_item_ids uuid[],
  p_their_item_id uuid,
  p_cash_amount_cents integer DEFAULT 0
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _uid uuid := auth.uid();
  _their_user uuid;
  _their_status text;
  _their_value integer;
  _their_margin_down integer;
  _their_min integer;
  _my_sum bigint := 0;
  _cash integer := COALESCE(p_cash_amount_cents, 0);
  _ids uuid[] := COALESCE(p_my_item_ids, ARRAY[]::uuid[]);
  _match_id uuid;
  _id uuid;
  _count integer;
BEGIN
  IF _uid IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  IF _cash < 0 THEN RAISE EXCEPTION 'Valor em dinheiro inválido'; END IF;
  IF cardinality(_ids) = 0 AND _cash = 0 THEN
    RAISE EXCEPTION 'Selecione um item ou informe um valor em dinheiro';
  END IF;
  IF cardinality(_ids) > 3 THEN RAISE EXCEPTION 'Máximo de 3 itens por proposta'; END IF;

  SELECT user_id, status, market_value, margin_down
    INTO _their_user, _their_status, _their_value, _their_margin_down
    FROM public.items WHERE id = p_their_item_id FOR UPDATE;
  IF _their_user IS NULL THEN RAISE EXCEPTION 'Item alvo não encontrado'; END IF;
  IF _their_status <> 'active' THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
  IF public.is_user_suspended(_their_user) THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
  IF EXISTS(SELECT 1 FROM public.trade_item_reservations WHERE item_id=p_their_item_id OR item_id=ANY(_ids)) THEN
    RAISE EXCEPTION 'Item já comprometido em outra negociação';
  END IF;
  IF _their_user = _uid THEN RAISE EXCEPTION 'Não pode propor pelo próprio item'; END IF;
  IF EXISTS (
    SELECT 1 FROM public.blocked_users
    WHERE (blocker_id = _uid AND blocked_id = _their_user)
       OR (blocker_id = _their_user AND blocked_id = _uid)
  ) THEN RAISE EXCEPTION 'Usuário bloqueado'; END IF;

  IF cardinality(_ids) > 0 THEN
    SELECT COUNT(DISTINCT id), COALESCE(SUM(market_value), 0)
      INTO _count, _my_sum FROM public.items
      WHERE id = ANY(_ids) AND user_id = _uid AND status = 'active';
    IF _count <> cardinality(_ids) THEN RAISE EXCEPTION 'Itens inválidos ou inativos'; END IF;
  END IF;

  IF _their_value > 0 THEN
    _their_min := FLOOR(_their_value * (1.0 - COALESCE(_their_margin_down, 0) / 100.0))::integer;
    IF _my_sum + _cash < _their_min THEN
      RAISE EXCEPTION 'Oferta abaixo do mínimo aceito. Aumente o valor ou adicione itens.';
    END IF;
  END IF;

  INSERT INTO public.matches (
    user_a_id, user_b_id, item_a_id, item_b_id, status, cash_amount_cents, cash_payer_user_id
  ) VALUES (
    _uid, _their_user, _ids[1], p_their_item_id, 'proposal', _cash,
    CASE WHEN _cash > 0 THEN _uid ELSE NULL END
  ) RETURNING id INTO _match_id;

  FOREACH _id IN ARRAY _ids LOOP
    INSERT INTO public.match_items (match_id, user_id, item_id, side)
    VALUES (_match_id, _uid, _id, 'a');
  END LOOP;
  INSERT INTO public.match_items (match_id, user_id, item_id, side)
  VALUES (_match_id, _their_user, p_their_item_id, 'b');

  RETURN _match_id;
END;
$$;

