// @vitest-environment node
import {PGlite} from '@electric-sql/pglite';
import {readFileSync} from 'node:fs';
import {expect,it} from 'vitest';
it('allows cleanup of a fresh own video but protects references, foreign uploads and other buckets',async()=>{
 const db=new PGlite(),owner='00000000-0000-4000-8000-000000000001',item='00000000-0000-4000-8000-000000000002';const fresh=`${owner}/${item}/fresh.mp4`,saved=`${owner}/${item}/saved.mp4`,signed=`${owner}/${item}/legacy.mp4`;
 try{
 await db.exec(`CREATE ROLE authenticated;CREATE ROLE anon;CREATE SCHEMA auth;CREATE SCHEMA storage;
 CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
 CREATE TABLE item_videos(video_url text);CREATE TABLE storage.objects(bucket_id text,name text);ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;
 CREATE POLICY readers ON storage.objects FOR SELECT TO authenticated USING(true);GRANT USAGE ON SCHEMA public,auth,storage TO authenticated;GRANT SELECT,DELETE ON storage.objects TO authenticated;
 INSERT INTO storage.objects VALUES('item-videos','${fresh}'),('item-videos','${saved}'),('item-videos','${signed}'),('item-videos','${item}/${item}/foreign.mp4'),('item-images','${fresh}'),('item-videos','${owner}/bad/path.mp4');
 INSERT INTO item_videos VALUES('http://127.0.0.1/functions/v1/item-media/item-videos/${saved}'),('http://127.0.0.1/storage/v1/object/sign/item-videos/${signed}?token=legacy');`);
 await db.exec(readFileSync('supabase/migrations/20261022060000_unreferenced_video_upload_cleanup.sql','utf8'));
 await db.exec(`SELECT set_config('request.jwt.claim.sub','${owner}',false);SET ROLE authenticated;`);
 expect((await db.query('DELETE FROM storage.objects RETURNING name')).rows).toEqual([{name:fresh}]);
 await db.exec("RESET ROLE;SELECT set_config('request.jwt.claim.sub','',false);SET ROLE authenticated;");
 expect((await db.query('DELETE FROM storage.objects RETURNING name')).rows).toEqual([]);
 }finally{await db.close();}
}, 30_000);
