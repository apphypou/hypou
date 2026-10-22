// @vitest-environment node
import { afterAll, beforeAll, beforeEach, expect, it } from "vitest";
import { readFileSync } from "node:fs";
import { actors, items, createTradeDatabase, resetTradeDatabase, signIn } from "./helpers/tradeDatabase";
import type { PGlite } from "@electric-sql/pglite";

let db: PGlite;
beforeAll(async () => {
  db = await createTradeDatabase();
  await db.exec(`CREATE ROLE anon;
    CREATE POLICY "Users can insert proposals" ON matches FOR INSERT TO authenticated
      WITH CHECK (auth.uid() = user_a_id);
    CREATE POLICY "Match participants can insert match_items" ON match_items FOR INSERT TO authenticated
      WITH CHECK (auth.uid() = user_id);`);
  await db.exec(readFileSync("supabase/migrations/20260927120000_close_proposal_write_bypass.sql", "utf8"));
}, 30_000);
beforeEach(() => resetTradeDatabase(db));
afterAll(() => db?.close());

it("rejects a completed match forged through the direct table API", async () => {
  await expect(db.query(`INSERT INTO matches(user_a_id,user_b_id,item_a_id,item_b_id,status,confirmed_by_a,confirmed_by_b)
    VALUES ($1,$2,$3,$4,'completed',true,true)`,
  [actors.proposer, actors.owner, items.competing, items.target])).rejects.toThrow(/permission denied/);
  expect((await db.query("SELECT * FROM matches")).rows).toHaveLength(0);
});

it("preserves valid RPC creation and prevents direct item injection", async () => {
  const result = await db.query<{ id: string }>("SELECT create_proposal($1::uuid[],$2::uuid,0) AS id", [[items.offered],items.target]);
  const id = result.rows[0].id;
  expect((await db.query("SELECT status,confirmed_by_a,confirmed_by_b FROM matches WHERE id=$1", [id])).rows)
    .toEqual([{status:"proposal",confirmed_by_a:false,confirmed_by_b:false}]);
  await expect(db.query("INSERT INTO match_items(match_id,user_id,item_id,side) VALUES ($1,$2,$3,'a')",
    [id, actors.proposer, items.competing])).rejects.toThrow(/permission denied/);
});

it("legacy RPC rejects blocked users and third-party items", async () => {
  await expect(db.query("SELECT create_proposal($1::uuid[],$2::uuid)", [[items.competing],items.target])).rejects.toThrow(/inválidos/);
  await db.exec("RESET ROLE");
  await db.query("INSERT INTO blocked_users VALUES ($1,$2)", [actors.owner,actors.proposer]);
  await signIn(db,actors.proposer);
  await expect(db.query("SELECT create_proposal($1::uuid[],$2::uuid)", [[items.offered],items.target])).rejects.toThrow(/bloqueado/);
});

it("suspended and unauthenticated actors cannot create proposals", async () => {
  await db.exec("RESET ROLE");
  await db.query("INSERT INTO user_suspensions(user_id) VALUES ($1)", [actors.proposer]);
  await signIn(db,actors.proposer);
  await expect(db.query("SELECT create_proposal($1::uuid[],$2::uuid,0)", [[items.offered],items.target])).rejects.toThrow();
  await signIn(db,null);
  await expect(db.query("SELECT create_proposal($1::uuid[],$2::uuid,0)", [[items.offered],items.target])).rejects.toThrow(/autenticado/);
});
