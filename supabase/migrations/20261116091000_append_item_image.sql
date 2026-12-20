CREATE FUNCTION public.append_item_image(
  p_item_id uuid,
  p_image_url text,
  p_focal_x numeric,
  p_focal_y numeric,
  p_focal_scale numeric
)
RETURNS TABLE (id uuid, "position" integer)
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
BEGIN
  -- Hold the listing lock until its next position and media revision are committed.
  PERFORM 1 FROM public.items AS item
  WHERE item.id = p_item_id AND item.user_id = auth.uid()
    AND item.deleted_at IS NULL AND item.status <> 'deleted'
  FOR UPDATE;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'Anúncio indisponível' USING ERRCODE = '42501';
  END IF;

  RETURN QUERY
  INSERT INTO public.item_images AS image (item_id, image_url, position, focal_x, focal_y, focal_scale)
  SELECT p_item_id, p_image_url, COALESCE(MAX(existing.position), -1) + 1, p_focal_x, p_focal_y, p_focal_scale
  FROM public.item_images AS existing
  WHERE existing.item_id = p_item_id
  RETURNING image.id, image.position;
END;
$$;

REVOKE ALL ON FUNCTION public.append_item_image(uuid, text, numeric, numeric, numeric) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.append_item_image(uuid, text, numeric, numeric, numeric) TO authenticated;
