// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { existsSync, readFileSync } from "node:fs";
import { afterEach, describe, expect, it } from "vitest";
const alice = "00000000-0000-4000-8000-000000000001";
const bob = "00000000-0000-4000-8000-000000000002";
const outsider = "00000000-0000-4000-8000-000000000003";
const conversation = "00000000-0000-4000-8000-000000000010";
const message = "00000000-0000-4000-8000-000000000020";
const path = `${conversation}/${alice}/photo.png`;
const patch = "supabase/migrations/20261021230000_deleted_chat_media_cleanup.sql";
const previous = readFileSync("supabase/migrations/20260905120000_security_hardening.sql", "utf8");
const oldFunction = (name: string) => previous.match(new RegExp(`CREATE OR REPLACE FUNCTION public\\.${name}\\([\\s\\S]*?\\$\\$;`))![0];
let db: PGlite;
afterEach(async () => { await db?.close(); });
async function fixture(patched = true) {
  db = new PGlite();
  await db.exec(`
    CREATE ROLE authenticated; CREATE ROLE anon; CREATE ROLE service_role;
    CREATE SCHEMA auth; CREATE SCHEMA storage; CREATE SCHEMA private;
    CREATE TABLE storage.objects(bucket_id text, name text);
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$
      SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
    CREATE TABLE messages(id uuid PRIMARY KEY,conversation_id uuid,sender_id uuid,content text,
      message_type text,media_url text,deleted_at timestamptz,deleted_by uuid);
    CREATE TABLE background_jobs(id uuid DEFAULT gen_random_uuid(),kind text NOT NULL,
      dedupe_key text UNIQUE,payload jsonb,
      CONSTRAINT background_jobs_kind_check CHECK(kind IN ('moderation','wishlist','push','account_deletion')));
    ALTER TABLE background_jobs ENABLE ROW LEVEL SECURITY;
    CREATE FUNCTION is_conversation_participant(cid uuid) RETURNS boolean LANGUAGE sql STABLE AS $$
      SELECT cid='${conversation}'::uuid AND auth.uid() IN ('${alice}'::uuid,'${bob}'::uuid) $$;
    INSERT INTO messages VALUES('${message}','${conversation}','${alice}','Foto','image','chat-media-private:${path}',NULL,NULL);
    GRANT USAGE ON SCHEMA public,auth,storage TO authenticated,anon,service_role;
  `);
  await db.exec(oldFunction("can_access_private_chat_media"));
  await db.exec(oldFunction("soft_delete_message"));
  if (patched && existsSync(patch)) await db.exec(readFileSync(patch,"utf8"));
}
async function asUser(id: string) {
  await db.exec("RESET ROLE");
  await db.query("SELECT set_config('request.jwt.claim.sub',$1,false)",[id]);
  await db.exec("SET ROLE authenticated");
}
const access = async (name: string) => (await db.query<{allowed:boolean}>("SELECT can_access_private_chat_media($1,false) AS allowed",[name])).rows[0].allowed;
describe("deleted private chat attachments", () => {
  it("negative control: old policy still allows reading a deleted attachment",async()=>{
    await fixture(false); await asUser(alice); await db.query("SELECT soft_delete_message($1)",[message]);
    await asUser(bob); expect(await access(path)).toBe(true);
  }, 30_000);
  it("revokes recipient access and atomically queues the exact attachment",async()=>{
    await fixture(); await asUser(bob); expect(await access(path)).toBe(true);
    expect(await access(`${conversation}/${alice}/pending.png`)).toBe(false);
    await asUser(alice); expect(await access(`${conversation}/${alice}/pending.png`)).toBe(true);
    await db.query("SELECT soft_delete_message($1)",[message]);
    await asUser(bob); expect(await access(path)).toBe(false);
    await db.exec("RESET ROLE");
    expect((await db.query("SELECT kind,payload FROM background_jobs")).rows).toEqual([{
      kind:"chat_media_cleanup",payload:{media_path:path,conversation_id:conversation,user_id:alice},
    }]);
    expect((await db.query("SELECT media_url,content,deleted_at IS NOT NULL AS deleted FROM messages")).rows)
      .toEqual([{media_url:null,content:"",deleted:true}]);
  }, 30_000);
  it("does not permit outsiders, cross-sender deletion or client-created cleanup jobs",async()=>{
    await fixture(); await asUser(outsider); expect(await access(path)).toBe(false);
    expect(await access("not-a-uuid/file.png")).toBe(false);
    await expect(db.query("SELECT soft_delete_message($1)",[message])).rejects.toThrow("only_sender");
    await expect(db.exec("INSERT INTO background_jobs(kind,dedupe_key,payload) VALUES('chat_media_cleanup','attack','{}')")).rejects.toThrow(/permission denied/);
    await db.exec("RESET ROLE"); expect((await db.query("SELECT deleted_at FROM messages")).rows).toEqual([{deleted_at:null}]);
  }, 30_000);
  it("is idempotent and does not enqueue another user's path",async()=>{
    await fixture(); await asUser(alice);
    await db.query("SELECT soft_delete_message($1)",[message]); await db.query("SELECT soft_delete_message($1)",[message]);
    await db.exec("RESET ROLE"); expect((await db.query("SELECT id FROM background_jobs")).rows).toHaveLength(1);
    await db.exec(`UPDATE messages SET media_url='chat-media-private:${conversation}/${bob}/foreign.png',deleted_at=NULL`);
    await asUser(alice); await db.query("SELECT soft_delete_message($1)",[message]);
    await db.exec("RESET ROLE"); expect((await db.query("SELECT id FROM background_jobs")).rows).toHaveLength(1);
  }, 30_000);

  it("retires a private attachment only after its last reference is deleted", async () => {
    await fixture();
    await db.exec(readFileSync("supabase/migrations/20261107232000_preserve_shared_chat_attachments.sql", "utf8"));
    const duplicate = "00000000-0000-4000-8000-000000000021";
    await db.query("INSERT INTO messages SELECT $1, conversation_id, sender_id, content, message_type, media_url, NULL, NULL FROM messages WHERE id=$2", [duplicate, message]);
    await asUser(alice);
    await expect(db.query("SELECT reserve_chat_media_cleanup($1)", [path])).rejects.toThrow(/permission denied/);
    await db.query("SELECT soft_delete_message($1)", [message]);

    const reserve = async () => {
      await db.exec("SET ROLE service_role");
      const { rows } = await db.query("SELECT reserve_chat_media_cleanup($1) AS reserved", [path]);
      await db.exec("RESET ROLE");
      return rows;
    };
    await db.exec("RESET ROLE");
    expect(await reserve()).toEqual([{ reserved: false }]);
    await asUser(bob);
    expect(await access(path)).toBe(true);

    await asUser(alice);
    await db.query("SELECT soft_delete_message($1)", [duplicate]);
    await db.exec("RESET ROLE");
    expect(await reserve()).toEqual([{ reserved: true }]);
    expect(await reserve()).toEqual([{ reserved: true }]);
    await expect(db.query("UPDATE messages SET media_url=$1 WHERE id=$2", ["chat-media-private:" + path, duplicate])).rejects.toThrow("chat_media_retired");
    await expect(db.query("INSERT INTO storage.objects VALUES ('chat-media-private', $1)", [path])).rejects.toThrow("chat_media_retired");
  }, 30_000);

  it("blocks direct deletion of a linked object and rejects a reference to a deleted upload", async () => {
    await fixture();
    await db.exec(readFileSync("supabase/migrations/20261107232000_preserve_shared_chat_attachments.sql", "utf8"));
    await db.exec(`
      ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;
      GRANT SELECT, DELETE ON storage.objects TO authenticated;
      CREATE POLICY "Owners can delete private chat media" ON storage.objects FOR DELETE TO authenticated USING (true);
      CREATE POLICY read_fixture ON storage.objects FOR SELECT TO authenticated USING (true);
    `);
    await db.exec(readFileSync("supabase/migrations/20261107233000_guard_referenced_chat_media_deletion.sql", "utf8"));
    const staged = `${conversation}/${alice}/staged.png`;
    await db.query("INSERT INTO storage.objects VALUES ('chat-media-private', $1), ('chat-media-private', $2)", [path, staged]);
    await asUser(alice);
    expect((await db.query("DELETE FROM storage.objects WHERE name=$1 RETURNING name", [path])).rows).toEqual([]);
    expect((await db.query("DELETE FROM storage.objects WHERE name=$1 RETURNING name", [staged])).rows).toEqual([{ name: staged }]);
    await db.exec("RESET ROLE");
    await expect(db.query("UPDATE messages SET media_url=$1 WHERE id=$2", ["chat-media-private:" + staged, message])).rejects.toThrow("media_not_found");
  }, 30_000);
});
