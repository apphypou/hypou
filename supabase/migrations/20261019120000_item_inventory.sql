-- One listing can represent several identical units. Values remain per unit.
ALTER TABLE public.items ADD COLUMN stock_quantity integer NOT NULL DEFAULT 1,
 ADD COLUMN reserved_quantity integer NOT NULL DEFAULT 0,
 ADD COLUMN available_quantity integer GENERATED ALWAYS AS (stock_quantity-reserved_quantity) STORED;
ALTER TABLE public.match_items ADD COLUMN quantity integer NOT NULL DEFAULT 1 CHECK(quantity BETWEEN 1 AND 9999);
ALTER TABLE public.trade_item_reservations DROP CONSTRAINT trade_item_reservations_pkey;
ALTER TABLE public.trade_item_reservations ADD PRIMARY KEY(item_id,match_id),
 ADD COLUMN quantity integer NOT NULL DEFAULT 1 CHECK(quantity BETWEEN 1 AND 9999);
-- Remove old reservations left behind by confirmation-only updates.
DELETE FROM public.trade_item_reservations r USING public.matches m WHERE r.match_id=m.id AND m.status<>'accepted';
-- Retain every accepted legacy negotiation, including old overlapping matches.
INSERT INTO public.trade_item_reservations(item_id,match_id)
SELECT x.item_id,m.id FROM public.matches m CROSS JOIN LATERAL (
 SELECT item_id FROM public.match_items WHERE match_id=m.id
 UNION SELECT m.item_a_id UNION SELECT m.item_b_id
) x WHERE m.status='accepted' AND x.item_id IS NOT NULL ON CONFLICT DO NOTHING;
UPDATE public.items i SET reserved_quantity=r.total,stock_quantity=greatest(i.stock_quantity,r.total)
FROM (SELECT item_id,sum(quantity)::integer total FROM public.trade_item_reservations GROUP BY item_id) r WHERE i.id=r.item_id;
-- Existing completed listings have no remaining units. Explicitly reactivated
-- listings keep their active state and default stock.
UPDATE public.items i SET stock_quantity=0
WHERE i.status='inactive' AND i.reserved_quantity=0
 AND EXISTS(SELECT 1 FROM public.matches m WHERE m.status='completed' AND
  (m.item_a_id=i.id OR m.item_b_id=i.id OR EXISTS(SELECT 1 FROM public.match_items mi WHERE mi.match_id=m.id AND mi.item_id=i.id)));
ALTER TABLE public.items ADD CONSTRAINT items_stock_bounds CHECK(stock_quantity BETWEEN 0 AND 9999 AND reserved_quantity BETWEEN 0 AND stock_quantity);

CREATE OR REPLACE FUNCTION public.guard_item_inventory() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
BEGIN
 IF TG_OP='INSERT' THEN
  IF NEW.stock_quantity<1 THEN RAISE EXCEPTION 'Informe ao menos uma unidade'; END IF;
  IF NEW.reserved_quantity<>0 THEN RAISE EXCEPTION 'Reserva de estoque é gerenciada pelo aplicativo'; END IF;
 ELSIF NEW.reserved_quantity IS DISTINCT FROM OLD.reserved_quantity AND pg_trigger_depth()=1 AND auth.uid() IS NOT NULL THEN
  RAISE EXCEPTION 'Reserva de estoque é gerenciada pelo aplicativo';
 END IF;
 IF NEW.stock_quantity=0 AND NEW.status='active' THEN NEW.status:='inactive'; END IF;
 RETURN NEW;
END; $$;
CREATE TRIGGER guard_item_inventory BEFORE INSERT OR UPDATE ON public.items FOR EACH ROW EXECUTE FUNCTION public.guard_item_inventory();
REVOKE ALL ON FUNCTION public.guard_item_inventory() FROM PUBLIC;

CREATE OR REPLACE FUNCTION public.create_quantity_proposal(p_my_item_ids uuid[],p_their_item_id uuid,
 p_cash_amount_cents integer DEFAULT 0,p_quantities integer[] DEFAULT NULL) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE uid uuid:=auth.uid(); ids uuid[]:=coalesce(p_my_item_ids,ARRAY[]::uuid[]);
 quantities integer[]; listing public.items; target public.items; offered bigint:=0; mid uuid; n integer;
BEGIN
 IF uid IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
 IF public.is_user_suspended(uid) THEN RAISE EXCEPTION 'account_suspended'; END IF;
 IF p_cash_amount_cents IS NULL OR p_cash_amount_cents<0 THEN RAISE EXCEPTION 'Valor em dinheiro inválido'; END IF;
 IF cardinality(ids)=0 AND p_cash_amount_cents=0 THEN RAISE EXCEPTION 'Selecione um item ou informe um valor em dinheiro'; END IF;
 IF cardinality(ids)>3 THEN RAISE EXCEPTION 'Máximo de 3 itens por proposta'; END IF;
 IF cardinality(ids)<>(SELECT count(DISTINCT x) FROM unnest(ids) x) THEN RAISE EXCEPTION 'Itens duplicados ou inválidos'; END IF;
 quantities:=coalesce(p_quantities,array_fill(1,ARRAY[cardinality(ids)]));
 IF cardinality(quantities)<>cardinality(ids) OR array_ndims(ids)>1 OR array_ndims(quantities)>1 OR (cardinality(ids)>0 AND (array_lower(ids,1)<>1 OR array_lower(quantities,1)<>1))
 OR EXISTS(SELECT 1 FROM unnest(quantities) q WHERE q IS NULL OR q<1 OR q>9999) THEN RAISE EXCEPTION 'Quantidade inválida'; END IF;
 -- A stable lock order serializes concurrent offers and stock edits.
 PERFORM id FROM public.items WHERE id=ANY(ids||p_their_item_id) ORDER BY id FOR UPDATE;
 SELECT * INTO target FROM public.items WHERE id=p_their_item_id;
 IF NOT FOUND OR target.status<>'active' OR target.available_quantity<1 OR public.is_user_suspended(target.user_id) THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
 IF target.user_id=uid THEN RAISE EXCEPTION 'Não pode propor pelo próprio item'; END IF;
 IF EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=uid AND blocked_id=target.user_id) OR (blocker_id=target.user_id AND blocked_id=uid)) THEN RAISE EXCEPTION 'Usuário bloqueado'; END IF;
 FOR n IN 1..cardinality(ids) LOOP
  SELECT * INTO listing FROM public.items WHERE id=ids[n];
  IF NOT FOUND OR listing.user_id<>uid OR listing.status<>'active' THEN RAISE EXCEPTION 'Itens inválidos ou inativos'; END IF;
  IF listing.available_quantity<quantities[n] THEN RAISE EXCEPTION 'Estoque insuficiente. Atualize a quantidade da proposta.'; END IF;
  offered:=offered+listing.market_value::bigint*quantities[n];
 END LOOP;
 IF offered+p_cash_amount_cents<floor(target.market_value*(1-coalesce(target.margin_down,0)/100.0)) THEN RAISE EXCEPTION 'Oferta abaixo do mínimo aceito. Aumente o valor ou adicione itens.'; END IF;
 INSERT INTO public.matches(user_a_id,user_b_id,item_a_id,item_b_id,status,cash_amount_cents,cash_payer_user_id)
 VALUES(uid,target.user_id,ids[1],target.id,'proposal',p_cash_amount_cents,CASE WHEN p_cash_amount_cents>0 THEN uid END) RETURNING id INTO mid;
 FOR n IN 1..cardinality(ids) LOOP
  INSERT INTO public.match_items(match_id,user_id,item_id,side,quantity) VALUES(mid,uid,ids[n],'a',quantities[n]);
 END LOOP;
 INSERT INTO public.match_items(match_id,user_id,item_id,side,quantity) VALUES(mid,target.user_id,target.id,'b',1);
 RETURN mid;
END; $$;
REVOKE ALL ON FUNCTION public.create_quantity_proposal(uuid[],uuid,integer,integer[]) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.create_quantity_proposal(uuid[],uuid,integer,integer[]) TO authenticated;
-- Old app versions keep offering one unit through the existing signature.
CREATE OR REPLACE FUNCTION public.create_proposal(p_my_item_ids uuid[],p_their_item_id uuid,p_cash_amount_cents integer DEFAULT 0)
RETURNS uuid LANGUAGE sql SECURITY DEFINER SET search_path=public AS $$
 SELECT public.create_quantity_proposal(p_my_item_ids,p_their_item_id,p_cash_amount_cents,NULL);
$$;

CREATE OR REPLACE FUNCTION public.reserve_trade_items() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$
DECLARE listing record; offered bigint:=0; target public.items;
BEGIN
 IF NEW.status='accepted' AND OLD.status IS DISTINCT FROM 'accepted' THEN
  -- Legacy proposals may lack match_items; fill their one-unit contract.
  INSERT INTO public.match_items(match_id,user_id,item_id,side)
   SELECT NEW.id,NEW.user_a_id,NEW.item_a_id,'a' WHERE NEW.item_a_id IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.match_items WHERE match_id=NEW.id AND item_id=NEW.item_a_id);
  INSERT INTO public.match_items(match_id,user_id,item_id,side) SELECT NEW.id,NEW.user_b_id,NEW.item_b_id,'b' WHERE NOT EXISTS(SELECT 1 FROM public.match_items WHERE match_id=NEW.id AND item_id=NEW.item_b_id);
  FOR listing IN SELECT i.*,mi.quantity,mi.side,mi.user_id AS offered_by FROM public.match_items mi JOIN public.items i ON i.id=mi.item_id WHERE mi.match_id=NEW.id ORDER BY i.id FOR UPDATE OF i LOOP
   IF listing.status<>'active' THEN RAISE EXCEPTION 'Item indisponível. Atualize a proposta.'; END IF;
   IF listing.available_quantity<listing.quantity THEN RAISE EXCEPTION 'Estoque insuficiente: unidades já comprometidas em outra negociação'; END IF;
   IF listing.id=NEW.item_b_id AND listing.side='b' AND listing.quantity=1 THEN SELECT * INTO target FROM public.items WHERE id=listing.id;
   ELSIF listing.side='a' AND listing.user_id=NEW.user_a_id AND listing.offered_by=NEW.user_a_id THEN offered:=offered+listing.market_value::bigint*listing.quantity;
   ELSE RAISE EXCEPTION 'Itens inválidos na proposta'; END IF;
   INSERT INTO public.trade_item_reservations(item_id,match_id,quantity) VALUES(listing.id,NEW.id,listing.quantity);
   UPDATE public.items SET reserved_quantity=reserved_quantity+listing.quantity WHERE id=listing.id;
  END LOOP;
  IF target.id IS NULL OR target.user_id<>NEW.user_b_id THEN RAISE EXCEPTION 'Item alvo indisponível'; END IF;
  IF public.is_user_suspended(NEW.user_a_id) OR public.is_user_suspended(NEW.user_b_id) OR EXISTS(SELECT 1 FROM public.blocked_users WHERE (blocker_id=NEW.user_a_id AND blocked_id=NEW.user_b_id) OR (blocker_id=NEW.user_b_id AND blocked_id=NEW.user_a_id)) THEN RAISE EXCEPTION 'Negociação indisponível para estes usuários'; END IF;
  IF offered+coalesce(NEW.cash_amount_cents,0)<floor(target.market_value*(1-coalesce(target.margin_down,0)/100.0)) THEN RAISE EXCEPTION 'Oferta abaixo do mínimo atual. Atualize a proposta.'; END IF;
 ELSIF OLD.status='accepted' AND NEW.status IN ('cancelled','completed','rejected') THEN
  FOR listing IN SELECT i.id,r.quantity FROM public.trade_item_reservations r JOIN public.items i ON i.id=r.item_id WHERE r.match_id=NEW.id ORDER BY i.id FOR UPDATE OF i LOOP
   UPDATE public.items SET reserved_quantity=reserved_quantity-listing.quantity,
    stock_quantity=stock_quantity-CASE WHEN NEW.status='completed' THEN listing.quantity ELSE 0 END,
    status=CASE WHEN NEW.status='completed' AND stock_quantity=listing.quantity AND status<>'deleted' THEN 'inactive' ELSE status END
   WHERE id=listing.id;
  END LOOP;
  DELETE FROM public.trade_item_reservations WHERE match_id=NEW.id;
 END IF;
 RETURN NEW;
END; $$;
DROP TRIGGER IF EXISTS reserve_trade_items ON public.matches;
CREATE TRIGGER zz_reserve_trade_items BEFORE UPDATE ON public.matches FOR EACH ROW EXECUTE FUNCTION public.reserve_trade_items();
REVOKE ALL ON FUNCTION public.reserve_trade_items() FROM PUBLIC;
REVOKE UPDATE,DELETE ON public.match_items FROM anon,authenticated;
-- The reservation trigger now consumes stock once, before completion commits.
CREATE OR REPLACE FUNCTION public.deactivate_items_on_trade_completion() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path=public AS $$ BEGIN RETURN NEW; END; $$;

CREATE OR REPLACE FUNCTION public.handle_trade_completion()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _conv_id uuid;
  _other record;
  _all_items uuid[];
BEGIN
  IF OLD.status IS DISTINCT FROM 'completed' AND NEW.status = 'completed' THEN
    SELECT id INTO _conv_id FROM public.conversations WHERE match_id = NEW.id LIMIT 1;
    IF _conv_id IS NOT NULL THEN
      INSERT INTO public.messages (conversation_id, sender_id, content, message_type)
      VALUES (_conv_id, NEW.user_a_id,
        CASE WHEN NEW.item_a_id IS NULL
          THEN 'Negociação concluída com sucesso! Avalie sua experiência.'
          ELSE 'Troca concluída com sucesso! Avalie seu trocador para fortalecer a comunidade.' END,
        'system');
    END IF;

    SELECT array_agg(mi.item_id) INTO _all_items FROM public.match_items mi JOIN public.items i ON i.id=mi.item_id WHERE mi.match_id=NEW.id AND i.stock_quantity=0;


    FOR _other IN
      UPDATE public.matches mm
      SET status = 'cancelled', updated_at = now()
      WHERE mm.id <> NEW.id
        AND mm.status IN ('proposal', 'accepted')
        AND (
          mm.item_a_id = ANY(_all_items)
          OR mm.item_b_id = ANY(_all_items)
          OR EXISTS (
            SELECT 1 FROM public.match_items mi
            WHERE mi.match_id = mm.id AND mi.item_id = ANY(_all_items)
          )
        )
      RETURNING id, user_a_id
    LOOP
      SELECT id INTO _conv_id FROM public.conversations WHERE match_id = _other.id LIMIT 1;
      IF _conv_id IS NOT NULL THEN
        INSERT INTO public.messages (conversation_id, sender_id, content, message_type)
        VALUES (_conv_id, _other.user_a_id,
          'Item indisponível: este item já foi negociado. Esta conversa foi encerrada.', 'system');
      END IF;
    END LOOP;
  END IF;
  RETURN NEW;
END;
$$;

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
    AND i.available_quantity>0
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
    AND o.available_quantity>0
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


-- Replenishing exhausted stock requires moderation again; removed listings stay removed.
create or replace function public.enforce_item_moderation_status()
returns trigger
language plpgsql
set search_path = public
as $$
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
$$;
