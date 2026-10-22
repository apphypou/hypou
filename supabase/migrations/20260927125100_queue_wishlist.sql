ALTER TABLE public.background_jobs DROP CONSTRAINT background_jobs_kind_check;
ALTER TABLE public.background_jobs ADD CONSTRAINT background_jobs_kind_check CHECK (kind IN ('moderation','wishlist'));
CREATE OR REPLACE FUNCTION public.notify_on_wishlist_item()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.status = 'active' AND NEW.deleted_at IS NULL THEN
    INSERT INTO public.background_jobs(kind,dedupe_key,payload)
    VALUES ('wishlist','wishlist:' || NEW.id || ':' || NEW.updated_at,
      jsonb_build_object('item_id',NEW.id,'item_version',NEW.updated_at))
    ON CONFLICT(dedupe_key) DO NOTHING;
  END IF;
  RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION public.process_wishlist_batch(p_item_id uuid,p_version timestamptz,p_after uuid DEFAULT NULL)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  listing public.items%ROWTYPE;
  wish public.wishlist_items%ROWTYPE;
  matched_id uuid;
  item_text text;
  item_name text;
  scanned integer := 0;
  last_id uuid;
BEGIN
  SELECT * INTO listing FROM public.items WHERE id=p_item_id FOR SHARE;
  IF NOT FOUND OR listing.status<>'active' OR listing.deleted_at IS NOT NULL OR listing.updated_at<>p_version THEN RETURN; END IF;
  item_text := public.normalize_wishlist_text(listing.name || ' ' || coalesce(listing.description,''));
  item_name := public.normalize_wishlist_text(listing.name);
  FOR wish IN SELECT * FROM public.wishlist_items WHERE is_active AND (p_after IS NULL OR id>p_after) ORDER BY id LIMIT 200
  LOOP
    scanned := scanned+1;
    last_id := wish.id;
    IF wish.user_id=listing.user_id OR EXISTS(SELECT 1 FROM public.blocked_users WHERE
      (blocker_id=wish.user_id AND blocked_id=listing.user_id) OR (blocker_id=listing.user_id AND blocked_id=wish.user_id)) THEN CONTINUE; END IF;
    IF NOT (item_name LIKE '%' || public.normalize_wishlist_text(wish.name) || '%'
      OR public.normalize_wishlist_text(wish.name) LIKE '%' || item_name || '%') THEN CONTINUE; END IF;
    IF wish.category IS NOT NULL AND public.normalize_wishlist_text(wish.category)<>public.normalize_wishlist_text(listing.category) THEN CONTINUE; END IF;
    IF wish.brand_model IS NOT NULL AND NOT (item_text LIKE '%' || public.normalize_wishlist_text(wish.brand_model) || '%'
      OR public.normalize_wishlist_text(wish.brand_model) LIKE '%' || item_text || '%') THEN CONTINUE; END IF;
    matched_id := NULL;
    INSERT INTO public.wishlist_item_matches(wish_id,item_id) VALUES(wish.id,listing.id)
      ON CONFLICT(wish_id,item_id) DO NOTHING RETURNING id INTO matched_id;
    IF matched_id IS NULL THEN CONTINUE; END IF;
    INSERT INTO public.notifications(user_id,type,title,body,data) VALUES(wish.user_id,'wishlist_item','Seu desejo apareceu!',
      format('%s acabou de chegar ao Hypou.',listing.name),jsonb_build_object('type','wishlist_item','item_id',listing.id,'wish_id',wish.id));
    PERFORM public.notify_push(wish.user_id,'Seu desejo apareceu!',format('%s acabou de chegar ao Hypou.',listing.name),
      jsonb_build_object('type','wishlist_item','item_id',listing.id,'wish_id',wish.id));
  END LOOP;
  IF scanned=200 THEN
    INSERT INTO public.background_jobs(kind,dedupe_key,payload) VALUES('wishlist','wishlist:' || listing.id || ':' || p_version || ':' || last_id,
      jsonb_build_object('item_id',listing.id,'item_version',p_version,'after',last_id)) ON CONFLICT(dedupe_key) DO NOTHING;
  END IF;
END;
$$;
REVOKE ALL ON FUNCTION public.process_wishlist_batch(uuid,timestamptz,uuid) FROM PUBLIC,anon,authenticated;
GRANT EXECUTE ON FUNCTION public.process_wishlist_batch(uuid,timestamptz,uuid) TO service_role;
CREATE INDEX IF NOT EXISTS wishlist_active_cursor_idx ON public.wishlist_items(id) WHERE is_active;
