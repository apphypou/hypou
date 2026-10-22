-- Verify the actual authenticated save path without keeping test data.
BEGIN;
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM auth.users LIMIT 1), true);
SET LOCAL ROLE authenticated;
DO $$
DECLARE
  wish_id uuid;
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'A test user is required'; END IF;
  INSERT INTO public.wishlist_items (user_id, name, category, brand_model)
    VALUES (auth.uid(), 'iPhone 15', 'Celulares', '256') RETURNING id INTO wish_id;
  IF NOT EXISTS (SELECT 1 FROM public.wishlist_items WHERE id = wish_id AND name = 'iPhone 15') THEN
    RAISE EXCEPTION 'Saved wish cannot be read back';
  END IF;
  UPDATE public.wishlist_items SET details = '256 GB', is_active = false WHERE id = wish_id;
  IF NOT EXISTS (SELECT 1 FROM public.wishlist_items WHERE id = wish_id AND details = '256 GB' AND NOT is_active) THEN
    RAISE EXCEPTION 'Wish update did not persist';
  END IF;
  BEGIN
    INSERT INTO public.wishlist_items (user_id, name) VALUES (gen_random_uuid(), 'Forbidden wish');
    RAISE EXCEPTION 'Cross-user insert was allowed';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  DELETE FROM public.wishlist_items WHERE id = wish_id;
  IF EXISTS (SELECT 1 FROM public.wishlist_items WHERE id = wish_id) THEN
    RAISE EXCEPTION 'Wish deletion failed';
  END IF;
END;
$$;
ROLLBACK;
