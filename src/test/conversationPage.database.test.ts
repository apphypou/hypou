// @vitest-environment node
import { beforeAll, afterAll, beforeEach, it, expect } from "vitest";
import { readFileSync } from "node:fs";
import { createTradeDatabase, resetTradeDatabase, signIn, actors, items } from "./helpers/tradeDatabase";
import type { PGlite } from "@electric-sql/pglite";
let db: PGlite;
beforeAll(async () => {
  db = await createTradeDatabase();
  await db.exec(`CREATE ROLE anon;
    ALTER TABLE conversations ADD COLUMN created_at timestamptz DEFAULT now();
    ALTER TABLE items ADD COLUMN name text DEFAULT 'Produto';
    CREATE TABLE public_profiles(user_id uuid,display_name text,avatar_url text);
    CREATE TABLE item_images(id uuid DEFAULT gen_random_uuid(),item_id uuid,image_url text,position integer);
    CREATE TABLE conversation_archives(user_id uuid,conversation_id uuid REFERENCES conversations(id) ON DELETE CASCADE);
    CREATE TABLE conversation_hype_states(user_id uuid,conversation_id uuid REFERENCES conversations(id) ON DELETE CASCADE,opened_at timestamptz);
    GRANT SELECT ON items,public_profiles,item_images,conversation_archives,conversation_hype_states TO authenticated;
  `);
  await db.exec(readFileSync("supabase/migrations/20260927121000_paginate_conversations.sql", "utf8"));
}, 30_000);
afterAll(() => db?.close());
beforeEach(async () => {
  await resetTradeDatabase(db);
  await db.exec("RESET ROLE");
  await db.query(`INSERT INTO matches(id,user_a_id,user_b_id,item_b_id,status,updated_at)
    SELECT md5(n::text)::uuid,$1,$2,$3,'accepted','2026-09-27' FROM generate_series(1,31) n`, [actors.proposer,actors.owner,items.target]);
  await db.exec("INSERT INTO conversations(match_id,created_at) SELECT id,'2026-09-27' FROM matches ON CONFLICT DO NOTHING");
  await signIn(db,actors.proposer);
});
it("pages tied timestamps without duplicates and does not expose another user's inbox", async () => {
  const first = (await db.query<{row:any}>("SELECT conversation_page('all',30) AS row")).rows.map(r=>r.row);
  expect(first).toHaveLength(30);
  const last = first.at(-1);
  const second = (await db.query<{row:any}>("SELECT conversation_page('all',30,$1,$2) AS row",[last.last_message_at,last.id])).rows.map(r=>r.row);
  expect(second).toHaveLength(1);
  expect(new Set([...first,...second].map(r=>r.id)).size).toBe(31);
  await signIn(db,actors.outsider);
  expect((await db.query("SELECT conversation_page('all',30)")).rows).toHaveLength(0);
});
it("counts histories above the REST row cap while returning only one preview", async () => {
  const id = (await db.query<{id:string}>("SELECT id FROM conversations LIMIT 1")).rows[0].id;
  await db.exec("RESET ROLE");
  // Sender is a participant; guard and real triggers remain installed.
  await db.query("SELECT set_config('request.jwt.claim.sub',$1,false)",[actors.owner]);
  await db.query(`INSERT INTO messages(conversation_id,sender_id,content,created_at)
    SELECT $1,$2,'message-' || n,'2026-09-28'::timestamptz + n * interval '1 second' FROM generate_series(1,1100) n`,[id,actors.owner]);
  await signIn(db,actors.proposer);
  const rows=(await db.query<{row:any}>("SELECT conversation_page('all',30) AS row")).rows.map(r=>r.row);
  expect(rows[0].id).toBe(id);
  expect(rows[0].unread_count).toBeGreaterThanOrEqual(1100);
  expect(rows[0].last_message.content).toBe('message-1100');
  expect(JSON.stringify(rows[0]).length).toBeLessThan(3000);
  expect(Number((await db.query<{n:number}>("SELECT my_unread_count() AS n")).rows[0].n)).toBeGreaterThanOrEqual(1100);
});
