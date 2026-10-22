CREATE TABLE public.wishlist_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  name text NOT NULL CHECK (char_length(btrim(name)) BETWEEN 2 AND 120),
  category text,
  brand_model text,
  details text,
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX wishlist_items_active_lookup_idx
  ON public.wishlist_items (is_active, category)
  WHERE is_active;

ALTER TABLE public.wishlist_items ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users can view own wishlist items"
  ON public.wishlist_items FOR SELECT TO authenticated
  USING (auth.uid() = user_id);

CREATE POLICY "Users can insert own wishlist items"
  ON public.wishlist_items FOR INSERT TO authenticated
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can update own wishlist items"
  ON public.wishlist_items FOR UPDATE TO authenticated
  USING (auth.uid() = user_id)
  WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can delete own wishlist items"
  ON public.wishlist_items FOR DELETE TO authenticated
  USING (auth.uid() = user_id);

CREATE TRIGGER update_wishlist_items_updated_at
  BEFORE UPDATE ON public.wishlist_items
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

CREATE TABLE public.wishlist_item_matches (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  wish_id uuid NOT NULL REFERENCES public.wishlist_items(id) ON DELETE CASCADE,
  item_id uuid NOT NULL REFERENCES public.items(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (wish_id, item_id)
);

ALTER TABLE public.wishlist_item_matches ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Users can view own wishlist matches"
  ON public.wishlist_item_matches FOR SELECT TO authenticated
  USING (
    EXISTS (
      SELECT 1 FROM public.wishlist_items w
      WHERE w.id = wish_id AND w.user_id = auth.uid()
    )
  );

CREATE OR REPLACE FUNCTION public.normalize_wishlist_text(value text)
RETURNS text
LANGUAGE sql
IMMUTABLE
STRICT
SET search_path = public
AS $$
  SELECT btrim(regexp_replace(
    translate(lower(value), 'áàâãäéèêëíìîïóòôõöúùûüç', 'aaaaaeeeeiiiiooooouuuuc'),
    '\s+', ' ', 'g'
  ));
$$;

CREATE OR REPLACE FUNCTION public.notify_on_wishlist_item()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
  wish record;
  matched_id uuid;
  item_text text := public.normalize_wishlist_text(NEW.name || ' ' || coalesce(NEW.description, ''));
  item_name text := public.normalize_wishlist_text(NEW.name);
BEGIN
  IF NEW.status <> 'active' OR NEW.deleted_at IS NOT NULL THEN
    RETURN NEW;
  END IF;

  FOR wish IN
    SELECT w.id, w.user_id, w.name
    FROM public.wishlist_items w
    WHERE w.is_active
      AND NEW.user_id <> w.user_id
      AND (
        item_name LIKE '%' || public.normalize_wishlist_text(w.name) || '%'
        OR public.normalize_wishlist_text(w.name) LIKE '%' || item_name || '%'
      )
      AND (
        w.category IS NULL
        OR public.normalize_wishlist_text(w.category) = public.normalize_wishlist_text(NEW.category)
      )
      AND (
        w.brand_model IS NULL
        OR item_text LIKE '%' || public.normalize_wishlist_text(w.brand_model) || '%'
        OR public.normalize_wishlist_text(w.brand_model) LIKE '%' || item_text || '%'
      )
  LOOP
    matched_id := NULL;
    INSERT INTO public.wishlist_item_matches (wish_id, item_id)
    VALUES (wish.id, NEW.id)
    ON CONFLICT (wish_id, item_id) DO NOTHING
    RETURNING id INTO matched_id;

    IF matched_id IS NULL THEN
      CONTINUE;
    END IF;

    INSERT INTO public.notifications (user_id, type, title, body, data)
    VALUES (
      wish.user_id,
      'wishlist_item',
      'Seu desejo apareceu!',
      format('%s acabou de chegar ao Hypou.', NEW.name),
      jsonb_build_object('type', 'wishlist_item', 'item_id', NEW.id, 'wish_id', wish.id)
    );

    PERFORM public.notify_push(
      wish.user_id,
      'Seu desejo apareceu!',
      format('%s acabou de chegar ao Hypou.', NEW.name),
      jsonb_build_object('type', 'wishlist_item', 'item_id', NEW.id, 'wish_id', wish.id)
    );
  END LOOP;

  RETURN NEW;
END;
$$;

CREATE TRIGGER notify_on_wishlist_item
  AFTER INSERT ON public.items
  FOR EACH ROW EXECUTE FUNCTION public.notify_on_wishlist_item();

REVOKE ALL ON FUNCTION public.normalize_wishlist_text(text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.notify_on_wishlist_item() FROM PUBLIC, anon, authenticated;
