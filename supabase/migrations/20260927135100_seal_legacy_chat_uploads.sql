-- New chat media is private. Keep historical reads until references have been
-- migrated, but do not allow old clients to create new public attachments.
DROP POLICY IF EXISTS "Users can upload own chat media" ON storage.objects;
DROP POLICY IF EXISTS "Users can update own chat media" ON storage.objects;
DO $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM storage.objects WHERE bucket_id='chat-media') THEN
   UPDATE storage.buckets SET public=false WHERE id='chat-media';
   DROP POLICY IF EXISTS "Public can view chat media" ON storage.objects;
 END IF;
END;
$$;
