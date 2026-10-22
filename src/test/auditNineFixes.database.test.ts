// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";

const owner = "00000000-0000-4000-8000-000000000001";
const item = "00000000-0000-4000-8000-000000000002";
const other = "00000000-0000-4000-8000-000000000003";
const prefix = "https://gfvqympaaglkplzbocbl.supabase.co/storage/v1/object/public/";
const photo = `${prefix}item-images/${owner}/${item}/photo.jpg`;
const video = `${prefix}item-videos/${owner}/${item}/video.mp4`;
let db: PGlite;
const status = async () => (await db.query<{ status: string }>("SELECT status FROM items")).rows[0].status;
const insertPhoto = (url = photo) => db.query("INSERT INTO item_images VALUES (1, $1, $2)", [item, url]);
const insertVideo = (url = video, thumbnail: string | null = photo) => db.query(
  "INSERT INTO item_videos(id,item_id,video_url,thumbnail_url) VALUES (1,$1,$2,$3)", [item, url, thumbnail]);

describe("auditNineFixes real PostgreSQL media and interests", () => {
  beforeAll(async () => {
    db = new PGlite();
    await db.exec(`
      CREATE ROLE anon; CREATE ROLE authenticated;
      CREATE SCHEMA auth; CREATE SCHEMA storage;
      CREATE FUNCTION auth.role() RETURNS text LANGUAGE sql AS $$ SELECT 'authenticated'::text $$;
      CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql AS $$ SELECT '${owner}'::uuid $$;
      CREATE TABLE items(id uuid PRIMARY KEY,user_id uuid,status text,moderation_reason text,moderation_reason_code text,moderation_model text,moderated_at timestamptz,updated_at timestamptz);
      CREATE TABLE item_images(id int PRIMARY KEY,item_id uuid,image_url text);
      CREATE TABLE item_videos(id int PRIMARY KEY,item_id uuid,video_url text,thumbnail_url text,view_count int DEFAULT 0,like_count int DEFAULT 0);
      CREATE TABLE storage.objects(bucket_id text,name text);
      CREATE TABLE user_categories(user_id uuid,category text NOT NULL,UNIQUE(user_id,category));
      ALTER TABLE user_categories ENABLE ROW LEVEL SECURITY;
      CREATE POLICY own_categories ON user_categories TO authenticated USING(user_id=auth.uid()) WITH CHECK(user_id=auth.uid());
      GRANT USAGE ON SCHEMA public,auth TO authenticated;
      GRANT SELECT,INSERT,DELETE ON user_categories TO authenticated;
    `);
    const previous = readFileSync("supabase/migrations/20260925130000_resolve_audit_findings.sql", "utf8");
    const start = previous.indexOf("CREATE OR REPLACE FUNCTION public.item_media_requires_moderation()");
    await db.exec(previous.slice(start, previous.indexOf("$$;", start) + 3));
    await db.exec(`
      CREATE TRIGGER item_images_require_moderation AFTER INSERT OR UPDATE OR DELETE ON item_images FOR EACH ROW EXECUTE FUNCTION item_media_requires_moderation();
    `);
    await db.exec(readFileSync("supabase/migrations/20260926140000_fix_media_validation_and_interests.sql", "utf8"));
    await db.exec(`
      CREATE TRIGGER validate_item_image_url BEFORE INSERT OR UPDATE OF item_id,image_url ON item_images FOR EACH ROW EXECUTE FUNCTION validate_item_media_url();
      CREATE TRIGGER validate_item_video_url BEFORE INSERT OR UPDATE OF item_id,video_url,thumbnail_url ON item_videos FOR EACH ROW EXECUTE FUNCTION validate_item_media_url();
    `);
  }, 30000);
  beforeEach(async () => {
    await db.exec(`RESET ROLE; TRUNCATE items,item_images,item_videos,storage.objects,user_categories;
      INSERT INTO items(id,user_id,status) VALUES('${item}','${owner}','active');
      INSERT INTO storage.objects VALUES('item-images','${owner}/${item}/photo.jpg'),('item-videos','${owner}/${item}/video.mp4'),('item-videos','${owner}/${item}/replacement.mp4');`);
  });
  afterAll(async () => { await db?.close(); });

  it("persists own images, videos and unchanged URL updates", async () => {
    await insertPhoto(); await insertVideo();
    await db.exec("UPDATE item_images SET image_url=image_url; UPDATE item_videos SET video_url=video_url");
    expect((await db.query("SELECT image_url FROM item_images")).rows).toEqual([{ image_url: photo }]);
    expect((await db.query("SELECT video_url FROM item_videos")).rows).toEqual([{ video_url: video }]);
  });
  it("preserves active listings when views and likes change", async () => {
    await insertVideo();
    await db.exec("UPDATE items SET status='active'; UPDATE item_videos SET view_count=view_count+1,like_count=like_count+1");
    expect(await status()).toBe("active");
    expect((await db.query("SELECT view_count,like_count FROM item_videos")).rows).toEqual([{view_count:1,like_count:1}]);
  });
  it("requires moderation after replacing or deleting actual media", async () => {
    await insertVideo();
    await db.exec("UPDATE items SET status='active'");
    await db.query("UPDATE item_videos SET video_url=$1", [video.replace("video.mp4", "replacement.mp4")]);
    expect(await status()).toBe("pending_moderation");
    await db.exec("UPDATE items SET status='active'; DELETE FROM item_videos");
    expect(await status()).toBe("pending_moderation");
  });
  it("rejects foreign and missing media and thumbnails", async () => {
    await expect(insertPhoto(photo.replace(owner, other))).rejects.toThrow("own Hypou storage");
    await expect(insertPhoto(photo.replace("photo.jpg", "missing.jpg"))).rejects.toThrow("object is missing");
    await expect(insertVideo(video.replace(owner, other))).rejects.toThrow("own Hypou storage");
    await expect(insertVideo(video, photo.replace(owner, other))).rejects.toThrow("thumbnail must belong");
    await expect(insertVideo(video, photo.replace("photo.jpg", "missing.jpg"))).rejects.toThrow("thumbnail object is missing");
    expect((await db.query("SELECT * FROM item_images")).rows).toHaveLength(0);
  });
  it("atomically persists interests and supports clearing them", async () => {
    await db.exec("SET ROLE authenticated");
    await db.query("SELECT replace_user_categories($1,$2)", [owner, ["Casa", "Casa", "Celulares"]]);
    expect((await db.query("SELECT category FROM user_categories ORDER BY category")).rows).toEqual([{category:"Casa"},{category:"Celulares"}]);
    await db.query("SELECT replace_user_categories($1,$2)", [owner, []]);
    expect((await db.query("SELECT * FROM user_categories")).rows).toHaveLength(0);
  });
  it("rejects unauthorized or failed replacements without losing saved interests", async () => {
    await db.exec(`INSERT INTO user_categories VALUES('${owner}','Casa'); SET ROLE authenticated`);
    await expect(db.query("SELECT replace_user_categories($1,$2)", [other, ["Celulares"]])).rejects.toThrow("Not authorized");
    await expect(db.query("SELECT replace_user_categories($1,$2)", [owner, [null]])).rejects.toThrow("not-null");
    expect((await db.query("SELECT category FROM user_categories")).rows).toEqual([{category:"Casa"}]);
  });
});
