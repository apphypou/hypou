BEGIN;

-- Profile changes queue server-side cleanup. Direct Storage deletion would
-- leave a profile referencing an object that no longer exists.
CREATE POLICY "Avatar deletion requires server cleanup"
ON storage.objects AS RESTRICTIVE FOR DELETE TO authenticated
USING (bucket_id <> 'avatars');

COMMIT;
