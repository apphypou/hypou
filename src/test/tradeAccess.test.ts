// @vitest-environment node
import type { PGlite } from "@electric-sql/pglite";
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import { actors, items, createTradeDatabase, resetTradeDatabase, signIn } from "./helpers/tradeDatabase";

let db: PGlite;
let matchId: string;
let conversationId: string;
beforeAll(async () => { db = await createTradeDatabase(); }, 30000);
beforeEach(async () => {
  await resetTradeDatabase(db);
  matchId = (await db.query<{ id: string }>("SELECT create_proposal($1::uuid[],$2,0) AS id", [[items.offered], items.target])).rows[0].id;
  await signIn(db, actors.owner);
  await db.query("SELECT accept_match($1)", [matchId]);
  conversationId = (await db.query<{ id: string }>("SELECT id FROM conversations WHERE match_id=$1", [matchId])).rows[0].id;
  await db.query("SELECT send_message($1,'Mensagem privada','text',NULL)", [conversationId]);
});
afterAll(async () => { await db?.close(); });

describe("trade RLS and guards on PostgreSQL", () => {
  it.each([actors.owner, actors.proposer])("allows participant %s to read the trade and chat", async userId => {
    await signIn(db, userId);
    expect((await db.query("SELECT id FROM matches")).rows).toEqual([{ id: matchId }]);
    expect((await db.query("SELECT id FROM conversations")).rows).toEqual([{ id: conversationId }]);
    expect((await db.query("SELECT content FROM messages")).rows).toEqual([{ content: "Mensagem privada" }]);
    expect((await db.query("SELECT item_id FROM match_items")).rows).toHaveLength(2);
  });

  it("hides the trade and chat from a third person and rejects sending or confirming", async () => {
    await signIn(db, actors.outsider);
    for (const table of ["matches", "match_items", "conversations", "messages"]) {
      expect((await db.query(`SELECT * FROM ${table}`)).rows).toEqual([]);
    }
    await expect(db.query("SELECT send_message($1,'Invasão','text',NULL)", [conversationId])).rejects.toThrow("forbidden");
    await expect(db.query("SELECT confirm_trade_delivery($1)", [matchId])).rejects.toThrow("não faz parte");
    expect((await db.query("UPDATE matches SET status='completed' WHERE id=$1 RETURNING id", [matchId])).rows).toEqual([]);
    await signIn(db, actors.owner);
    expect((await db.query("SELECT status FROM matches WHERE id=$1", [matchId])).rows).toEqual([{ status: "accepted" }]);
    expect((await db.query("SELECT content FROM messages")).rows).toEqual([{ content: "Mensagem privada" }]);
  });

  it("rejects a forged confirmation and direct completion even for a participant", async () => {
    await expect(db.query("UPDATE matches SET confirmed_by_a=true WHERE id=$1", [matchId])).rejects.toThrow("Only user_a");
    await expect(db.query("UPDATE matches SET status='completed' WHERE id=$1", [matchId])).rejects.toThrow("both confirmations");
    expect((await db.query("SELECT status,confirmed_by_a,confirmed_by_b FROM matches WHERE id=$1", [matchId])).rows)
      .toEqual([{ status: "accepted", confirmed_by_a: false, confirmed_by_b: false }]);
  });

  it("rejects a forged sender and system messages through direct inserts", async () => {
    await expect(db.query("INSERT INTO messages(conversation_id,sender_id,content,message_type) VALUES($1,$2,'Forjada','text')",
      [conversationId, actors.proposer])).rejects.toThrow("invalid_message_insert");
    await expect(db.query("INSERT INTO messages(conversation_id,sender_id,content,message_type) VALUES($1,$2,'Concluída','system')",
      [conversationId, actors.owner])).rejects.toThrow("invalid_message_insert");
    expect((await db.query("SELECT content FROM messages")).rows).toEqual([{ content: "Mensagem privada" }]);
  });

  it("keeps history after a block but rejects new communication in both directions", async () => {
    await db.exec("RESET ROLE");
    await db.query("INSERT INTO blocked_users VALUES($1,$2)", [actors.owner, actors.proposer]);
    for (const userId of [actors.owner, actors.proposer]) {
      await signIn(db, userId);
      expect((await db.query("SELECT content FROM messages")).rows).toEqual([{ content: "Mensagem privada" }]);
      await expect(db.query("SELECT send_message($1,'Nova','text',NULL)", [conversationId])).rejects.toThrow("conversation_blocked");
      await expect(db.query("INSERT INTO messages(conversation_id,sender_id,content) VALUES($1,$2,'Nova')",
        [conversationId, userId])).rejects.toThrow("row-level security");
    }
  });

  it("rejects anonymous and suspended users without persisting a message", async () => {
    await signIn(db, null);
    await expect(db.query("SELECT send_message($1,'Nova','text',NULL)", [conversationId])).rejects.toThrow("not_authenticated");
    await db.exec("RESET ROLE");
    await db.query("INSERT INTO user_suspensions VALUES($1,NULL)", [actors.owner]);
    await signIn(db, actors.owner);
    await expect(db.query("SELECT send_message($1,'Nova','text',NULL)", [conversationId])).rejects.toThrow("account_suspended");
    expect((await db.query("SELECT content FROM messages")).rows).toEqual([{ content: "Mensagem privada" }]);
  });
});
