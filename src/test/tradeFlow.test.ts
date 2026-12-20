// @vitest-environment node
import { readFileSync } from "node:fs";
import type { PGlite } from "@electric-sql/pglite";
import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { actors, items, createTradeDatabase, resetTradeDatabase, signIn, tradeRpc } from "./helpers/tradeDatabase";
import { acceptProposal, confirmTrade, createProposal, rejectProposal } from "@/services/matchService";
import { sendMessage } from "@/services/messageService";

const { rpc } = vi.hoisted(() => ({ rpc: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: { rpc } }));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
let db: PGlite;
beforeAll(async () => {
  db = await createTradeDatabase();
  await db.exec(`
    CREATE ROLE anon;
    CREATE ROLE service_role;
    CREATE SCHEMA private;
    CREATE TABLE auth.users(id uuid PRIMARY KEY);
    INSERT INTO auth.users VALUES ('${actors.proposer}'), ('${actors.owner}'), ('${actors.outsider}');
    CREATE FUNCTION public.create_quantity_proposal(uuid[], uuid, integer, integer[])
    RETURNS uuid LANGUAGE sql AS $$ SELECT public.create_proposal($1, $2, $3) $$;
  `);
  await db.exec(readFileSync("supabase/migrations/20261107230000_proposal_submission_receipts.sql", "utf8"));
}, 30000);
beforeEach(async () => {
  await resetTradeDatabase(db);
  rpc.mockImplementation((name, params) => {
    const query = tradeRpc(db, name, params);
    return Object.assign(query, { abortSignal: () => query });
  });
});
afterAll(async () => { await db?.close(); });
const propose = () => createProposal(actors.proposer, [items.offered], items.target, actors.owner);
const readMatch = async (id: string) => (await db.query("SELECT status,confirmed_by_a,confirmed_by_b FROM matches WHERE id=$1", [id])).rows[0];

// Services call migration-defined PostgreSQL functions; assertions read stored rows independently.
describe("trade lifecycle integration", () => {
  it.each([false, true])("persists proposal → chat → both confirmations (cash-only: %s)", async cashOnly => {
    const { id } = cashOnly
      ? await createProposal(actors.proposer, [], items.target, actors.owner, 10000)
      : await propose();
    expect(await readMatch(id)).toMatchObject({ status: "proposal", confirmed_by_a: false, confirmed_by_b: false });
    expect((await db.query("SELECT * FROM conversations WHERE match_id=$1", [id])).rows).toHaveLength(0);
    expect((await db.query("SELECT item_id FROM match_items WHERE match_id=$1", [id])).rows).toHaveLength(cashOnly ? 1 : 2);
    await signIn(db, actors.owner);
    await acceptProposal(id, actors.owner);
    const [{ id: conversationId }] = (await db.query<{ id: string }>("SELECT id FROM conversations WHERE match_id=$1", [id])).rows;
    await sendMessage(conversationId, actors.owner, "  Podemos combinar a entrega?  ");
    await signIn(db, actors.proposer);
    await sendMessage(conversationId, actors.proposer, "Sim!");
    const messages = (await db.query("SELECT sender_id,content FROM messages WHERE conversation_id=$1", [conversationId])).rows;
    expect(messages).toEqual(expect.arrayContaining([
      { sender_id: actors.owner, content: "Podemos combinar a entrega?" },
      { sender_id: actors.proposer, content: "Sim!" },
    ]));
    await confirmTrade(id, actors.proposer);
    expect(await readMatch(id)).toMatchObject({ status: "accepted", confirmed_by_a: true, confirmed_by_b: false });
    await confirmTrade(id, actors.proposer);
    expect(await readMatch(id)).toMatchObject({ status: "accepted", confirmed_by_b: false });
    await signIn(db, actors.owner);
    await confirmTrade(id, actors.owner);
    expect(await readMatch(id)).toEqual({ status: "completed", confirmed_by_a: true, confirmed_by_b: true });
    await db.exec("RESET ROLE");
    expect((await db.query("SELECT status FROM items WHERE id=$1", [items.target])).rows).toEqual([{ status: "inactive" }]);
    expect((await db.query("SELECT status FROM items WHERE id=$1", [items.offered])).rows).toEqual([{ status: cashOnly ? "active" : "inactive" }]);
    expect((await db.query("SELECT id FROM messages WHERE conversation_id=$1 AND message_type='system'", [conversationId])).rows).toHaveLength(1);
  });

  it("rejects forbidden acceptance and premature confirmation without changing the proposal", async () => {
    const { id } = await propose();
    await expect(acceptProposal(id)).rejects.toThrow("Apenas o dono");
    await expect(confirmTrade(id)).rejects.toThrow("não pode ser confirmada");
    expect(await readMatch(id)).toEqual({ status: "proposal", confirmed_by_a: false, confirmed_by_b: false });
    await signIn(db, actors.outsider);
    await expect(acceptProposal(id)).rejects.toThrow("Apenas o dono");
    await expect(confirmTrade(id)).rejects.toThrow("não faz parte");
  });

  it("rolls back invalid, foreign and duplicate proposals", async () => {
    await expect(createProposal(actors.proposer, [items.competing], items.target, actors.owner)).rejects.toThrow("Itens inválidos");
    await expect(createProposal(actors.proposer, [], items.target, actors.owner, 1)).rejects.toThrow("mínimo");
    expect((await db.query("SELECT id FROM matches")).rows).toHaveLength(0);
    const { id } = await propose();
    await expect(propose()).rejects.toThrow();
    expect((await db.query("SELECT id FROM matches")).rows).toEqual([{ id }]);
    expect((await db.query("SELECT id FROM match_items")).rows).toHaveLength(2);
  });

  it("allows a new proposal after rejection and keeps the old history", async () => {
    const first = await propose();
    await signIn(db, actors.owner);
    await rejectProposal(first.id);
    await expect(acceptProposal(first.id)).rejects.toThrow("já foi respondida");
    await signIn(db, actors.proposer);
    const second = await propose();
    expect(second.id).not.toBe(first.id);
    expect(await readMatch(first.id)).toMatchObject({ status: "rejected" });
    expect(await readMatch(second.id)).toMatchObject({ status: "proposal" });
  });

  it("cancels a third person's competing proposal when the selected trade completes", async () => {
    const chosen = await propose();
    await signIn(db, actors.outsider);
    const competing = await createProposal(actors.outsider, [items.competing], items.target, actors.owner);
    await signIn(db, actors.owner);
    await acceptProposal(chosen.id);
    await confirmTrade(chosen.id);
    await signIn(db, actors.proposer);
    await confirmTrade(chosen.id);
    expect(await readMatch(chosen.id)).toMatchObject({ status: "completed" });
    await signIn(db, actors.outsider);
    expect(await readMatch(competing.id)).toMatchObject({ status: "cancelled" });
  });
});
