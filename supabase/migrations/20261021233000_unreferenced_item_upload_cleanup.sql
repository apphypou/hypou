BEGIN;
-- Roll back fresh failed uploads without deleting a published photo or video thumbnail.
CREATE OR REPLACE FUNCTION public.can_cleanup_item_image_upload(p_path text)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT auth.uid() IS NOT NULL
    AND split_part(p_path, '/', 1) = auth.uid()::text
    AND p_path ~ '^[0-9a-f-]{36}/[0-9a-f-]{36}/[a-zA-Z0-9_-]+\.[a-zA-Z0-9]+$'
    AND NOT EXISTS (
      SELECT 1 FROM public.item_images i
      WHERE right(i.image_url, length('/item-images/' || p_path)) = '/item-images/' || p_path
    )
    AND NOT EXISTS (
      SELECT 1 FROM public.item_videos v
      WHERE right(v.thumbnail_url, length('/item-images/' || p_path)) = '/item-images/' || p_path
    );
$$;
REVOKE ALL ON FUNCTION public.can_cleanup_item_image_upload(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_cleanup_item_image_upload(text) TO authenticated;
CREATE POLICY "Owners can remove unreferenced item image uploads"
ON storage.objects FOR DELETE TO authenticated USING (
  bucket_id = 'item-images' AND public.can_cleanup_item_image_upload(name)
);
COMMIT;
