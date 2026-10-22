-- Preserve negotiation history when a user proposes the same pair again.
ALTER TABLE public.matches DROP CONSTRAINT IF EXISTS matches_items_unique;
CREATE UNIQUE INDEX IF NOT EXISTS matches_one_open_item_pair
  ON public.matches (item_a_id, item_b_id)
  WHERE item_a_id IS NOT NULL AND status IN ('proposal', 'accepted');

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

-- Completion cancels competing offers in the same trigger transaction. The
-- status guard must recognize those system cancellations, including offers
-- proposed by a third user, without relaxing ordinary client cancellations.
CREATE OR REPLACE FUNCTION public.enforce_matches_update_guard()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _uid uuid := auth.uid();
  _system_close boolean := false;
BEGIN
  IF _uid IS NULL OR public.has_role(_uid, 'admin'::public.app_role) THEN
    RETURN NEW;
  END IF;

  IF NEW.user_a_id IS DISTINCT FROM OLD.user_a_id
     OR NEW.user_b_id IS DISTINCT FROM OLD.user_b_id
     OR NEW.item_a_id IS DISTINCT FROM OLD.item_a_id
     OR NEW.item_b_id IS DISTINCT FROM OLD.item_b_id
     OR NEW.created_at IS DISTINCT FROM OLD.created_at
     OR NEW.cash_amount_cents IS DISTINCT FROM OLD.cash_amount_cents
     OR NEW.cash_payer_user_id IS DISTINCT FROM OLD.cash_payer_user_id THEN
    RAISE EXCEPTION 'Cannot modify immutable match fields';
  END IF;

  IF NEW.confirmed_by_a IS DISTINCT FROM OLD.confirmed_by_a
     AND _uid IS DISTINCT FROM OLD.user_a_id THEN
    RAISE EXCEPTION 'Only user_a can change confirmed_by_a';
  END IF;
  IF NEW.confirmed_by_b IS DISTINCT FROM OLD.confirmed_by_b
     AND _uid IS DISTINCT FROM OLD.user_b_id THEN
    RAISE EXCEPTION 'Only user_b can change confirmed_by_b';
  END IF;

  IF NEW.status IS DISTINCT FROM OLD.status THEN
    IF OLD.status IN ('completed', 'cancelled', 'rejected') THEN
      RAISE EXCEPTION 'Cannot change status from %', OLD.status;
    END IF;
    IF OLD.status = 'proposal' AND NEW.status IN ('accepted', 'rejected')
       AND _uid IS DISTINCT FROM OLD.user_b_id THEN
      RAISE EXCEPTION 'Only target owner can accept/reject proposal';
    END IF;

    IF NEW.status = 'cancelled' AND pg_trigger_depth() > 1 THEN
      SELECT EXISTS (
        SELECT 1 FROM public.matches completed
        WHERE completed.id <> OLD.id AND completed.status = 'completed'
          AND (
            OLD.item_a_id IN (completed.item_a_id, completed.item_b_id)
            OR OLD.item_b_id IN (completed.item_a_id, completed.item_b_id)
            OR EXISTS (
              SELECT 1 FROM public.match_items other_item
              JOIN public.match_items completed_item ON completed_item.item_id = other_item.item_id
              WHERE other_item.match_id = OLD.id AND completed_item.match_id = completed.id
            )
          )
      ) INTO _system_close;
    END IF;

    IF NEW.status = 'cancelled' THEN
      IF OLD.status = 'proposal' AND NOT _system_close AND _uid IS DISTINCT FROM OLD.user_a_id THEN
        RAISE EXCEPTION 'Only proposer can cancel proposal';
      END IF;
      IF OLD.status = 'accepted' AND NOT _system_close AND _uid NOT IN (OLD.user_a_id, OLD.user_b_id) THEN
        RAISE EXCEPTION 'Only participants can cancel an accepted negotiation';
      END IF;
      IF OLD.status NOT IN ('proposal', 'accepted') THEN
        RAISE EXCEPTION 'Cannot cancel a match from status %', OLD.status;
      END IF;
    END IF;
    IF NEW.status = 'completed' THEN
      IF OLD.status <> 'accepted'
         OR NOT (COALESCE(NEW.confirmed_by_a, false) AND COALESCE(NEW.confirmed_by_b, false)) THEN
        RAISE EXCEPTION 'Cannot complete match before both confirmations';
      END IF;
    END IF;
  END IF;

  IF NEW.cancelled_at IS DISTINCT FROM OLD.cancelled_at
     OR NEW.cancelled_by IS DISTINCT FROM OLD.cancelled_by
     OR NEW.cancellation_reason IS DISTINCT FROM OLD.cancellation_reason THEN
    IF NEW.status <> 'cancelled' OR OLD.status NOT IN ('proposal', 'accepted') THEN
      RAISE EXCEPTION 'Invalid cancellation metadata change';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

-- A wish should be announced after moderation approves an item, not when the
-- item is first created with pending_moderation status.
DROP TRIGGER IF EXISTS notify_on_wishlist_item ON public.items;
CREATE TRIGGER notify_on_wishlist_item_activated
AFTER UPDATE OF status ON public.items
FOR EACH ROW
WHEN (OLD.status IS DISTINCT FROM 'active' AND NEW.status = 'active')
EXECUTE FUNCTION public.notify_on_wishlist_item();

-- Removing a photo/video can change what a buyer sees just as much as adding
-- one, so the remaining listing must be moderated again.
CREATE OR REPLACE FUNCTION public.item_media_requires_moderation()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  target_item_id uuid := CASE WHEN TG_OP = 'DELETE' THEN OLD.item_id ELSE NEW.item_id END;
BEGIN
  IF auth.role() = 'service_role' THEN
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
  END IF;
  UPDATE public.items
  SET status = 'pending_moderation',
      moderation_reason = NULL, moderation_reason_code = NULL,
      moderation_model = NULL, moderated_at = NULL, updated_at = now()
  WHERE id = target_item_id AND status IN ('active', 'rejected', 'pending_moderation');
  RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;
DROP TRIGGER IF EXISTS item_images_require_moderation ON public.item_images;
CREATE TRIGGER item_images_require_moderation
AFTER INSERT OR UPDATE OR DELETE ON public.item_images
FOR EACH ROW EXECUTE FUNCTION public.item_media_requires_moderation();
DROP TRIGGER IF EXISTS item_videos_require_moderation ON public.item_videos;
CREATE TRIGGER item_videos_require_moderation
AFTER INSERT OR UPDATE OR DELETE ON public.item_videos
FOR EACH ROW EXECUTE FUNCTION public.item_media_requires_moderation();

-- An approved image or video URL must point to an immutable object in this
-- item's own public bucket. Users can add a new object and update the DB row,
-- which returns the listing to moderation.
DROP POLICY IF EXISTS "Users can update item images" ON storage.objects;
DROP POLICY IF EXISTS "Users can delete item images" ON storage.objects;
DROP POLICY IF EXISTS "Users can update own item videos" ON storage.objects;
DROP POLICY IF EXISTS "Users can delete own item videos" ON storage.objects;

-- Replace the row atomically: deleting it before inserting the new video can
-- lose the original if the new write fails.
CREATE POLICY "Users can update own videos" ON public.item_videos
FOR UPDATE TO authenticated
USING (user_id = auth.uid() AND EXISTS (
  SELECT 1 FROM public.items WHERE id = item_id AND user_id = auth.uid()
))
WITH CHECK (user_id = auth.uid() AND EXISTS (
  SELECT 1 FROM public.items WHERE id = item_id AND user_id = auth.uid()
));

CREATE OR REPLACE FUNCTION public.validate_item_media_url()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, storage
AS $$
DECLARE
  _owner uuid;
  _bucket text := CASE WHEN TG_TABLE_NAME = 'item_images' THEN 'item-images' ELSE 'item-videos' END;
  _url text := CASE WHEN TG_TABLE_NAME = 'item_images' THEN NEW.image_url ELSE NEW.video_url END;
  _prefix text;
  _path text;
  _thumbnail_prefix text;
  _thumbnail_bucket text;
  _thumbnail_path text;
BEGIN
  IF auth.role() = 'service_role' THEN RETURN NEW; END IF;
  IF TG_OP = 'UPDATE' THEN
    IF (TG_TABLE_NAME = 'item_images'
        AND NEW.item_id IS NOT DISTINCT FROM OLD.item_id
        AND NEW.image_url IS NOT DISTINCT FROM OLD.image_url)
       OR (TG_TABLE_NAME = 'item_videos'
           AND NEW.item_id IS NOT DISTINCT FROM OLD.item_id
           AND NEW.video_url IS NOT DISTINCT FROM OLD.video_url
           AND NEW.thumbnail_url IS NOT DISTINCT FROM OLD.thumbnail_url) THEN
      RETURN NEW;
    END IF;
  END IF;

  SELECT user_id INTO _owner FROM public.items WHERE id = NEW.item_id;
  _prefix := 'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/'
    || _bucket || '/' || _owner || '/' || NEW.item_id || '/';
  IF _owner IS NULL OR _url IS NULL OR left(_url, length(_prefix)) <> _prefix THEN
    RAISE EXCEPTION 'Item media must use its own Hypou storage bucket';
  END IF;
  _path := substring(_url FROM length('https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/' || _bucket || '/') + 1);
  IF NOT EXISTS (
    SELECT 1 FROM storage.objects WHERE bucket_id = _bucket AND name = _path
  ) THEN
    RAISE EXCEPTION 'Item media object is missing';
  END IF;

  IF TG_TABLE_NAME = 'item_videos' AND NEW.thumbnail_url IS NOT NULL THEN
    _thumbnail_bucket := CASE
      WHEN NEW.thumbnail_url LIKE 'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/item-images/%'
        THEN 'item-images' ELSE 'item-videos' END;
    _thumbnail_prefix := 'https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/'
      || _thumbnail_bucket || '/' || _owner || '/' || NEW.item_id || '/';
    IF left(NEW.thumbnail_url, length(_thumbnail_prefix)) <> _thumbnail_prefix THEN
      RAISE EXCEPTION 'Video thumbnail must belong to this item';
    END IF;
    _thumbnail_path := substring(NEW.thumbnail_url FROM
      length('https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/' || _thumbnail_bucket || '/') + 1);
    IF NOT EXISTS (
      SELECT 1 FROM storage.objects
      WHERE bucket_id = _thumbnail_bucket AND name = _thumbnail_path
    ) THEN RAISE EXCEPTION 'Video thumbnail object is missing'; END IF;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER validate_item_image_url
BEFORE INSERT OR UPDATE OF item_id, image_url ON public.item_images
FOR EACH ROW EXECUTE FUNCTION public.validate_item_media_url();
CREATE TRIGGER validate_item_video_url
BEFORE INSERT OR UPDATE OF item_id, video_url, thumbnail_url ON public.item_videos
FOR EACH ROW EXECUTE FUNCTION public.validate_item_media_url();
REVOKE ALL ON FUNCTION public.validate_item_media_url() FROM PUBLIC, anon, authenticated;
