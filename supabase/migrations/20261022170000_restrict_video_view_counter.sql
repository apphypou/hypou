CREATE OR REPLACE FUNCTION public.increment_video_view(p_video_id uuid)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;

  UPDATE public.item_videos v
  SET view_count = view_count + 1
  FROM public.items i
  WHERE v.id = p_video_id AND i.id = v.item_id AND i.status = 'active';
END;
$$;

REVOKE ALL ON FUNCTION public.increment_video_view(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.increment_video_view(uuid) TO authenticated;
