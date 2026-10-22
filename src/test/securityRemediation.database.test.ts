// @vitest-environment node
import { PGlite } from "@electric-sql/pglite";
import { readFileSync } from "node:fs";
import { afterEach, describe, expect, it } from "vitest";

const alice = "00000000-0000-4000-8000-000000000001";
const bob = "00000000-0000-4000-8000-000000000002";
const outsider = "00000000-0000-4000-8000-000000000003";
const conversation = "00000000-0000-4000-8000-000000000010";
const message = "00000000-0000-4000-8000-000000000020";
const old = readFileSync("supabase/migrations/20260905120000_security_hardening.sql", "utf8");
const definition = (name: string) => old.match(new RegExp(`CREATE OR REPLACE FUNCTION public\\.${name}\\([\\s\\S]*?\\$\\$;`))![0];
let db: PGlite;
afterEach(async () => { await db?.close(); });

async function fixture(patched = true) {
  db = new PGlite();
  await db.exec(`
    CREATE ROLE authenticated; CREATE ROLE anon; CREATE ROLE service_role;
    CREATE SCHEMA auth;
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS
      $$ SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
    CREATE TABLE messages(id uuid PRIMARY KEY,conversation_id uuid,sender_id uuid,
      content text,message_type text,media_url text,created_at timestamptz DEFAULT now(),
      read_at timestamptz,deleted_at timestamptz,deleted_by uuid);
    ALTER TABLE messages ENABLE ROW LEVEL SECURITY;
    CREATE FUNCTION is_conversation_participant(cid uuid) RETURNS boolean LANGUAGE sql STABLE AS
      $$ SELECT cid='${conversation}'::uuid AND auth.uid() IN ('${alice}'::uuid,'${bob}'::uuid) $$;
    CREATE POLICY "read" ON messages FOR SELECT TO authenticated USING (is_conversation_participant(conversation_id));
    CREATE POLICY "update" ON messages FOR UPDATE TO authenticated
      USING (is_conversation_participant(conversation_id)) WITH CHECK (is_conversation_participant(conversation_id));
    GRANT USAGE ON SCHEMA public,auth TO authenticated,anon,service_role;
    GRANT SELECT,UPDATE ON messages TO authenticated;
    INSERT INTO messages(id,conversation_id,sender_id,content,message_type)
      VALUES('${message}','${conversation}','${bob}','Mensagem original','text');
    CREATE TABLE waitlist(id uuid DEFAULT gen_random_uuid(),email text UNIQUE,position integer,
      referral_code text DEFAULT 'aabbccddeeff',referred_by text,created_at timestamptz DEFAULT now(),converted_at timestamptz);
    ALTER TABLE waitlist ENABLE ROW LEVEL SECURITY;
    CREATE TABLE uptime_checks(component text,status text,latency_ms integer,checked_at timestamptz);
    ALTER TABLE uptime_checks ENABLE ROW LEVEL SECURITY;
    CREATE FUNCTION record_database_uptime_check() RETURNS void LANGUAGE sql SECURITY DEFINER AS
      $$ INSERT INTO uptime_checks VALUES('database','operational',NULL,now()) $$;
  `);
  await db.exec(definition("enforce_messages_update_guard"));
  await db.exec(definition("soft_delete_message"));
  await db.exec(definition("join_waitlist"));
  await db.exec("CREATE TRIGGER message_guard BEFORE UPDATE ON messages FOR EACH ROW EXECUTE FUNCTION enforce_messages_update_guard();");
  if (patched) await db.exec(readFileSync("supabase/migrations/20261006120000_security_remediation.sql", "utf8"));
}
async function asUser(id: string) {
  await db.exec("RESET ROLE");
  await db.query("SELECT set_config('request.jwt.claim.sub',$1,false)", [id]);
  await db.exec("SET ROLE authenticated");
}

describe("security remediation", () => {
  it("legacy negative control reproduces cross-sender mutation with an unset trusted flag", async () => {
    await fixture(false);
    await asUser(alice);
    expect((await db.query("SELECT current_setting('hypou.trusted_message_mutation',true) AS flag")).rows).toEqual([{flag:null}]);
    await db.exec(`UPDATE messages SET content='Falsificada',message_type='system' WHERE id='${message}'`);
    expect((await db.query("SELECT content,sender_id,message_type FROM messages")).rows)
      .toEqual([{content:"Falsificada",sender_id:bob,message_type:"system"}]);
  }, 30_000);
  it("rejects direct edits to another sender and preserves read receipts and sender deletion", async () => {
    await fixture(); await asUser(alice);
    for (const assignment of ["content='Falsificada'", "message_type='system'", "media_url='https://example.invalid/tracker'", "deleted_at=now()"])
      await expect(db.exec(`UPDATE messages SET ${assignment} WHERE id='${message}'`)).rejects.toThrow(/permission denied/);
    await expect(db.query("SELECT soft_delete_message($1)",[message])).rejects.toThrow(/only_sender/);
    await db.exec(`UPDATE messages SET read_at=now() WHERE id='${message}'`);
    expect((await db.query("SELECT read_at IS NOT NULL AS read FROM messages")).rows).toEqual([{read:true}]);
    await asUser(outsider);
    expect((await db.query(`UPDATE messages SET read_at=now() WHERE id='${message}' RETURNING id`)).rows).toEqual([]);
    await asUser(bob); await db.query("SELECT soft_delete_message($1)",[message]);
    expect((await db.query("SELECT content,deleted_by FROM messages")).rows).toEqual([{content:"",deleted_by:bob}]);
  }, 30_000);
  it("rejects mutation with an unset trusted flag even if a future grant is too broad", async () => {
    await fixture(); await db.exec("GRANT UPDATE ON messages TO authenticated"); await asUser(alice);
    await expect(db.exec(`UPDATE messages SET content='Falsificada' WHERE id='${message}'`)).rejects.toThrow(/only be changed by server actions/);
  }, 30_000);
  it("preserves registration and referrals without exposing whether an email already exists", async () => {
    await fixture(); await db.exec("SET ROLE anon");
    const first = await db.query("SELECT join_waitlist(' Synthetic@example.invalid ','112233445566') AS response");
    const again = await db.query("SELECT join_waitlist('synthetic@example.invalid') AS response");
    expect(first.rows).toEqual([{response:{accepted:true}}]); expect(again.rows).toEqual(first.rows);
    await expect(db.query("SELECT join_waitlist(NULL)")).rejects.toThrow(/invalid_waitlist_registration/);
    await expect(db.query("SELECT join_waitlist('invalid')")).rejects.toThrow(/invalid_waitlist_registration/);
    await db.exec("RESET ROLE");
    expect((await db.query("SELECT email,position,referred_by FROM waitlist")).rows)
      .toEqual([{email:"synthetic@example.invalid",position:1,referred_by:"112233445566"}]);
  }, 30_000);
  it("rejects anonymous and ordinary-user monitoring writes, preserving the service probe", async () => {
    await fixture();
    for (const role of ["anon","authenticated"]) {
      await db.exec(`RESET ROLE; SET ROLE ${role}`);
      await expect(db.query("SELECT record_database_uptime_check()")).rejects.toThrow(/permission denied/);
    }
    await db.exec("RESET ROLE; SET ROLE service_role; SELECT record_database_uptime_check(); RESET ROLE;");
    expect((await db.query("SELECT count(*)::int AS count FROM uptime_checks")).rows).toEqual([{count:1}]);
  }, 30_000);
});
