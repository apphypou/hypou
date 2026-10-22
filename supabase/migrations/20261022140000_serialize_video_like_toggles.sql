CREATE OR REPLACE FUNCTION public.toggle_video_like(p_video_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  _user_id uuid := auth.uid();
  _liked boolean;
BEGIN
  IF _user_id IS NULL THEN RAISE EXCEPTION 'Unauthorized'; END IF;

  PERFORM 1 FROM public.item_videos WHERE id = p_video_id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Video not found'; END IF;

  IF EXISTS (SELECT 1 FROM public.video_likes WHERE video_id = p_video_id AND user_id = _user_id) THEN
    DELETE FROM public.video_likes WHERE video_id = p_video_id AND user_id = _user_id;
    UPDATE public.item_videos SET like_count = GREATEST(like_count - 1, 0) WHERE id = p_video_id;
    _liked := false;
  ELSE
    INSERT INTO public.video_likes (video_id, user_id) VALUES (p_video_id, _user_id);
    UPDATE public.item_videos SET like_count = like_count + 1 WHERE id = p_video_id;
    _liked := true;
  END IF;
  RETURN _liked;
END;
$$;

REVOKE ALL ON FUNCTION public.toggle_video_like(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.toggle_video_like(uuid) TO authenticated;
