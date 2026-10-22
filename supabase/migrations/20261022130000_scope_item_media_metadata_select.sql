DROP POLICY IF EXISTS "Anyone can view item images" ON public.item_images;
CREATE POLICY "Visible item media references" ON public.item_images
  FOR SELECT USING (EXISTS (
    SELECT 1 FROM public.items i WHERE i.id = item_images.item_id
  ));

DROP POLICY IF EXISTS "Anyone can view item videos" ON public.item_videos;
CREATE POLICY "Visible item media references" ON public.item_videos
  FOR SELECT USING (EXISTS (
    SELECT 1 FROM public.items i WHERE i.id = item_videos.item_id
  ));
