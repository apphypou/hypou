BEGIN;

-- One matching rule for existing listings, newly approved listings and reads.
CREATE VIEW private.wish_candidates AS
SELECT w.id AS wish_id, w.user_id, i.id AS item_id, i.name, i.location, i.market_value
FROM public.wishlist_items w
JOIN public.items i ON i.user_id <> w.user_id
WHERE w.is_active AND i.status='active' AND i.deleted_at IS NULL AND i.available_quantity > 0
  AND EXISTS (SELECT FROM public.item_images im WHERE im.item_id=i.id)
  AND (w.category IS NULL OR public.normalize_wishlist_text(w.category)=public.normalize_wishlist_text(i.category))
  AND (strpos(public.normalize_wishlist_text(i.name), public.normalize_wishlist_text(w.name)) > 0
    OR strpos(public.normalize_wishlist_text(w.name), public.normalize_wishlist_text(i.name)) > 0)
  AND (w.brand_model IS NULL OR strpos(public.normalize_wishlist_text(i.name || ' ' || coalesce(i.description,'')),
    public.normalize_wishlist_text(w.brand_model)) > 0)
  AND NOT private.users_blocked(w.user_id,i.user_id)
  AND NOT private.is_user_suspended(w.user_id) AND NOT private.is_user_suspended(i.user_id);
REVOKE ALL ON private.wish_candidates FROM PUBLIC, anon, authenticated;

CREATE FUNCTION private.match_saved_wish() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  first_item uuid;
  total bigint;
  message text;
  payload jsonb;
BEGIN
  IF NOT NEW.is_active THEN RETURN NEW; END IF;
  WITH added AS (
    INSERT INTO public.wishlist_item_matches(wish_id,item_id)
    SELECT wish_id,item_id FROM private.wish_candidates WHERE wish_id=NEW.id
    ON CONFLICT (wish_id,item_id) DO NOTHING RETURNING item_id
  )
  SELECT count(*), min(item_id::text)::uuid INTO total,first_item FROM added;
  IF total > 0 THEN
    message := CASE WHEN total=1 THEN format('Encontramos um anúncio para seu desejo “%s”.', NEW.name)
      ELSE format('Encontramos %s anúncios para “%s”. Confira em Explorar.', total, NEW.name) END;
    payload := jsonb_build_object('type','wishlist_item','item_id',first_item,'wish_id',NEW.id);
    INSERT INTO public.notifications(user_id,type,title,body,data)
      VALUES(NEW.user_id,'wishlist_item','Seu desejo deu match!',message,payload);
    PERFORM public.notify_push(NEW.user_id,'Seu desejo deu match!',message,payload);
  END IF;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION private.match_saved_wish() FROM PUBLIC,anon,authenticated;
CREATE TRIGGER match_saved_wish AFTER INSERT OR UPDATE OF name,category,brand_model,is_active
  ON public.wishlist_items FOR EACH ROW EXECUTE FUNCTION private.match_saved_wish();

-- Keep the existing worker and its 200-wish cursor. A stock change may
-- advance updated_at between approval and delivery, so check live eligibility.
DROP TRIGGER IF EXISTS notify_on_wishlist_item_activated ON public.items;
CREATE TRIGGER notify_on_wishlist_item_activated
AFTER INSERT OR UPDATE OF status,name,description,category,stock_quantity,reserved_quantity,deleted_at
ON public.items FOR EACH ROW WHEN (NEW.status='active' AND NEW.deleted_at IS NULL AND NEW.available_quantity>0)
EXECUTE FUNCTION public.notify_on_wishlist_item();

CREATE OR REPLACE FUNCTION public.process_wishlist_batch(p_item_id uuid,p_version timestamptz,p_after uuid DEFAULT NULL)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  page_ids uuid[];
  recipient record;
  payload jsonb;
  message text;
BEGIN
  PERFORM 1 FROM public.items WHERE id=p_item_id AND status='active' AND deleted_at IS NULL
    AND available_quantity>0 FOR SHARE;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT array_agg(id ORDER BY id) INTO page_ids FROM (
    SELECT id FROM public.wishlist_items WHERE is_active AND (p_after IS NULL OR id>p_after)
    ORDER BY id LIMIT 200
  ) page;
  FOR recipient IN
    WITH added AS (
      INSERT INTO public.wishlist_item_matches(wish_id,item_id)
      SELECT wish_id,item_id FROM private.wish_candidates
      WHERE item_id=p_item_id AND wish_id=ANY(page_ids)
      ON CONFLICT(wish_id,item_id) DO NOTHING RETURNING wish_id
    )
    SELECT DISTINCT ON (w.user_id) w.user_id,w.id,i.name
    FROM added JOIN public.wishlist_items w ON w.id=added.wish_id
    JOIN public.items i ON i.id=p_item_id ORDER BY w.user_id,w.id
  LOOP
    payload := jsonb_build_object('type','wishlist_item','item_id',p_item_id,'wish_id',recipient.id);
    message := format('%s combina com o que você procura.',recipient.name);
    INSERT INTO public.notifications(user_id,type,title,body,data)
      VALUES(recipient.user_id,'wishlist_item','Seu desejo deu match!',message,payload);
    PERFORM public.notify_push(recipient.user_id,'Seu desejo deu match!',message,payload);
  END LOOP;
  IF cardinality(page_ids)=200 THEN
    INSERT INTO public.background_jobs(kind,dedupe_key,payload)
    VALUES ('wishlist','wishlist:' || p_item_id || ':' || p_version || ':' || page_ids[200],
      jsonb_build_object('item_id',p_item_id,'item_version',p_version,'after',page_ids[200]))
    ON CONFLICT(dedupe_key) DO NOTHING;
  END IF;
END;
$$;
REVOKE ALL ON FUNCTION public.process_wishlist_batch(uuid,timestamptz,uuid) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.process_wishlist_batch(uuid,timestamptz,uuid) TO service_role;

-- Existing users get the list without a burst of historical pushes.
INSERT INTO public.wishlist_item_matches(wish_id,item_id)
SELECT wish_id,item_id FROM private.wish_candidates ON CONFLICT(wish_id,item_id) DO NOTHING;

CREATE FUNCTION public.get_wish_matches(p_offset integer DEFAULT 0)
RETURNS TABLE(item_id uuid,name text,location text,market_value bigint,image_url text,total bigint)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  WITH unique_items AS (
    SELECT c.item_id,c.name,c.location,c.market_value::bigint,max(m.created_at) AS matched_at
    FROM public.wishlist_item_matches m
    JOIN private.wish_candidates c USING(wish_id,item_id)
    WHERE c.user_id=auth.uid()
    GROUP BY c.item_id,c.name,c.location,c.market_value
  )
  SELECT u.item_id,u.name,u.location,u.market_value,
    (SELECT im.image_url FROM public.item_images im WHERE im.item_id=u.item_id ORDER BY im.position LIMIT 1),
    count(*) OVER ()
  FROM unique_items u ORDER BY matched_at DESC,u.item_id LIMIT 30 OFFSET greatest(p_offset,0);
$$;
REVOKE ALL ON FUNCTION public.get_wish_matches(integer) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.get_wish_matches(integer) TO authenticated;
-- The match is created after moderation, often after the feed refresh.
DO $$
BEGIN
  IF EXISTS (SELECT FROM pg_publication WHERE pubname='supabase_realtime')
    AND NOT EXISTS (SELECT FROM pg_publication_tables WHERE pubname='supabase_realtime'
      AND schemaname='public' AND tablename='notifications') THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.notifications;
  END IF;
END;
$$;
COMMIT;
