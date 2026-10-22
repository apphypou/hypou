-- Failed uploads may be removed only while no saved video references their bytes.
CREATE OR REPLACE FUNCTION public.can_cleanup_item_video_upload(p_path text)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT auth.uid() IS NOT NULL
    AND split_part(p_path, '/', 1) = auth.uid()::text
    AND p_path ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
    AND NOT EXISTS (
      SELECT 1 FROM public.item_videos v
      WHERE right(split_part(split_part(v.video_url, '?', 1), '#', 1), length('/item-videos/' || p_path)) = '/item-videos/' || p_path
    );
$$;
REVOKE ALL ON FUNCTION public.can_cleanup_item_video_upload(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_cleanup_item_video_upload(text) TO authenticated;
CREATE POLICY "Owners can remove unreferenced item video uploads"
ON storage.objects FOR DELETE TO authenticated USING (
  bucket_id = 'item-videos' AND public.can_cleanup_item_video_upload(name)
);
