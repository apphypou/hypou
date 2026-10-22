// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { afterAll, beforeAll, expect, it } from "vitest";
let db: PGlite;
const owner = "00000000-0000-4000-8000-000000000001", viewer = "00000000-0000-4000-8000-000000000002";
const item = "00000000-0000-4000-8000-000000000003";
const origin = "https://storage.example.test", path = `${owner}/${item}/photo.jpg`, orphan = `${owner}/${item}/orphan.jpg`;
const file = (name: string) => readFileSync(`supabase/migrations/${name}.sql`, "utf8");
beforeAll(async () => {
  db = new PGlite();
  await db.exec(`CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role BYPASSRLS;
    CREATE SCHEMA auth; CREATE SCHEMA storage;
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
    CREATE FUNCTION auth.role() RETURNS text LANGUAGE sql STABLE AS $$SELECT current_setting('request.jwt.claim.role',true)$$;
    CREATE FUNCTION is_staff(uuid) RETURNS boolean LANGUAGE sql STABLE AS $$SELECT false$$;
    CREATE FUNCTION storage.foldername(text) RETURNS text[] LANGUAGE sql AS $$SELECT string_to_array($1,'/')$$;
    CREATE TABLE storage.buckets(id text PRIMARY KEY,public boolean);
    CREATE TABLE storage.objects(bucket_id text,name text);
    ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;
    CREATE POLICY "Item images are publicly accessible" ON storage.objects FOR SELECT USING(bucket_id='item-images');
    CREATE POLICY "Anyone can view item videos storage" ON storage.objects FOR SELECT USING(bucket_id='item-videos');
    CREATE POLICY upload ON storage.objects FOR INSERT TO authenticated WITH CHECK(split_part(name,'/',1)=auth.uid()::text);
    CREATE TABLE runtime_settings(name text PRIMARY KEY,value text);
    CREATE TABLE profiles(user_id uuid PRIMARY KEY,latitude float8,longitude float8);
    CREATE TABLE items(id uuid PRIMARY KEY,user_id uuid,name text,status text,latitude float8,longitude float8,moderation_reason text,moderation_reason_code text,moderation_model text,moderated_at timestamptz,updated_at timestamptz DEFAULT now());
    CREATE TABLE item_images(id uuid PRIMARY KEY DEFAULT gen_random_uuid(),item_id uuid,image_url text);
    CREATE TABLE item_videos(item_id uuid,video_url text,thumbnail_url text);
    CREATE TABLE matches(id uuid PRIMARY KEY,user_a_id uuid,user_b_id uuid,status text,created_at timestamptz DEFAULT now());
    ALTER TABLE items ENABLE ROW LEVEL SECURITY; ALTER TABLE matches ENABLE ROW LEVEL SECURITY;
    CREATE POLICY items_read ON items FOR SELECT USING(status='active' OR user_id=auth.uid());
    CREATE POLICY matches_read ON matches FOR SELECT USING(user_a_id=auth.uid() OR user_b_id=auth.uid());
    GRANT USAGE ON SCHEMA public,storage,auth TO authenticated,anon,service_role;
    GRANT SELECT,INSERT,UPDATE ON items,profiles,item_images,item_videos,matches,storage.objects TO authenticated;
    GRANT SELECT ON items,item_images,item_videos,storage.objects TO anon;
    INSERT INTO runtime_settings VALUES('storage_public_origin','${origin}');
    INSERT INTO storage.buckets VALUES('item-images',true),('item-videos',true);
    INSERT INTO storage.objects VALUES('item-images','${path}'),('item-images','${orphan}');
    INSERT INTO items(id,user_id,name,status,latitude,longitude) VALUES('${item}','${owner}','Carro','active',-23.556,-46.631);
    INSERT INTO profiles VALUES('${owner}',-23.556,-46.631);
    INSERT INTO item_images(item_id,image_url) VALUES('${item}','${origin}/storage/v1/object/public/item-images/${path}');
    INSERT INTO matches(id,user_a_id,user_b_id,status) VALUES(gen_random_uuid(),'${owner}','${viewer}','proposal'),(gen_random_uuid(),'${owner}','${owner}','completed');`);
  const old = file("20260925130000_resolve_audit_findings");
  await db.exec(old.slice(old.indexOf("CREATE OR REPLACE FUNCTION public.item_media_requires_moderation()"), old.indexOf("-- An approved image")));
  await db.exec(file("20260927132000_environment_media_origin").slice(file("20260927132000_environment_media_origin").indexOf("CREATE OR REPLACE FUNCTION")));
  await db.exec(`CREATE TRIGGER validate_item_image_url BEFORE INSERT OR UPDATE OF item_id,image_url ON item_images FOR EACH ROW EXECUTE FUNCTION validate_item_media_url();
    CREATE TRIGGER validate_item_video_url BEFORE INSERT OR UPDATE OF item_id,video_url,thumbnail_url ON item_videos FOR EACH ROW EXECUTE FUNCTION validate_item_media_url();`);
  await db.exec(file("20261005120000_private_item_media"));
  await db.exec(file("20261005121000_approximate_coordinates"));
  await db.exec(file("20261005122000_match_pagination"));
},30000);
afterAll(() => db?.close());
it("preserves existing approval while migrating media URLs and denies raw anonymous reads", async () => {
  expect((await db.query<{status:string}>("SELECT status FROM items")).rows[0].status).toBe("active");
  expect((await db.query<{image_url:string}>("SELECT image_url FROM item_images")).rows[0].image_url).toBe(`${origin}/functions/v1/item-media/item-images/${path}`);
  expect((await db.query<{public:boolean}>("SELECT public FROM storage.buckets")).rows.every(bucket => !bucket.public)).toBe(true);
  await db.exec("SET ROLE anon");
  expect((await db.query("SELECT * FROM storage.objects")).rows).toHaveLength(0);
  await expect(db.query("SELECT is_public_item_media('item-images',$1)",[path])).rejects.toThrow(/permission denied/);
  await db.exec("RESET ROLE");
});
it("authorizes only referenced approved objects at the public gateway", async () => {
  const allowed = async (name: string) => (await db.query<{allowed:boolean}>("SELECT is_public_item_media('item-images',$1) AS allowed",[name])).rows[0].allowed;
  expect(await allowed(path)).toBe(true); expect(await allowed(orphan)).toBe(false);
  expect(await allowed(`${owner}/invalid/photo.jpg`)).toBe(false);
  await db.exec("UPDATE items SET status='pending_moderation'");
  expect(await allowed(path)).toBe(false);
  await db.exec("UPDATE items SET status='rejected'"); expect(await allowed(path)).toBe(false);
  await db.exec("UPDATE items SET status='active'");
});
it("allows owner preview but rejects another user's pending media and unreferenced uploads", async () => {
  await db.exec(`UPDATE items SET status='pending_moderation'; SELECT set_config('request.jwt.claim.sub','${owner}',false); SET ROLE authenticated;`);
  expect((await db.query("SELECT * FROM storage.objects")).rows).toHaveLength(2);
  await db.exec(`RESET ROLE; SELECT set_config('request.jwt.claim.sub','${viewer}',false); SET ROLE authenticated;`);
  expect((await db.query("SELECT * FROM storage.objects")).rows).toHaveLength(0);
  await expect(db.exec(`INSERT INTO storage.objects VALUES('item-images','${viewer}/${item}/stolen.jpg')`)).rejects.toThrow(/row-level security/);
  await db.exec("RESET ROLE; UPDATE items SET status='active'");
});
it("normalizes old beta writes, returns edited media to moderation, and rejects external or missing objects", async () => {
  await db.exec(`SELECT set_config('request.jwt.claim.role','authenticated',false); SELECT set_config('request.jwt.claim.sub','${owner}',false); SET ROLE authenticated;`);
  await db.exec(`UPDATE item_images SET image_url='${origin}/storage/v1/object/public/item-images/${path}'`);
  expect((await db.query<{status:string}>("SELECT status FROM items")).rows[0].status).toBe("pending_moderation");
  for (const url of [`https://attacker.test/${path}`, `${origin}/functions/v1/item-media/item-images/${owner}/${item}/missing.jpg`, `${origin}/functions/v1/item-media/item-images/${path}?token=x`]) {
    await expect(db.query("UPDATE item_images SET image_url=$1",[url])).rejects.toThrow(/own Hypou|missing/);
  }
  await db.exec("RESET ROLE; UPDATE items SET status='active'");
});
it("rounds old and new precise coordinates at the database boundary and rejects invalid pairs", async () => {
  expect((await db.query("SELECT latitude,longitude FROM items")).rows[0]).toEqual({latitude:-23.6,longitude:-46.6});
  await db.exec("UPDATE profiles SET latitude=41.123456,longitude=-72.987654");
  expect((await db.query("SELECT latitude,longitude FROM profiles")).rows[0]).toEqual({latitude:41.1,longitude:-73});
  await expect(db.exec("UPDATE profiles SET latitude=91")).rejects.toThrow(/inválidas/);
  await expect(db.exec("UPDATE profiles SET longitude=NULL")).rejects.toThrow(/ambas/);
});
it("counts the user's proposals without counting another account's history", async () => {
  await db.exec(`SELECT set_config('request.jwt.claim.sub','${viewer}',false); SET ROLE authenticated;`);
  expect((await db.query<{counts:unknown}>("SELECT my_match_counts() AS counts")).rows[0].counts).toEqual({all:1,received:1,sent:0,cancelled:0,completed:0});
  await db.exec("RESET ROLE");
});
