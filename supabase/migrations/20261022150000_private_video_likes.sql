DROP POLICY IF EXISTS "Anyone can view video likes" ON public.video_likes;
DROP POLICY IF EXISTS "Users can insert own likes" ON public.video_likes;
DROP POLICY IF EXISTS "Users can delete own likes" ON public.video_likes;
CREATE POLICY "Users can view own likes" ON public.video_likes
  FOR SELECT TO authenticated USING (auth.uid() = user_id);

REVOKE ALL ON public.video_likes FROM PUBLIC, anon;
REVOKE INSERT, UPDATE, DELETE ON public.video_likes FROM authenticated;
GRANT SELECT ON public.video_likes TO authenticated;
