BEGIN;

REVOKE ALL ON FUNCTION public.can_cleanup_item_image_upload(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.can_cleanup_item_video_upload(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_cleanup_item_image_upload(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.can_cleanup_item_video_upload(text) TO authenticated;

DROP POLICY IF EXISTS "Owners can remove unreferenced item image uploads" ON storage.objects;
CREATE POLICY "Owners can remove unreferenced item image uploads"
ON storage.objects FOR DELETE TO authenticated USING (
  bucket_id = 'item-images' AND public.can_cleanup_item_image_upload(name)
);

COMMIT;
