import { PGlite } from "@electric-sql/pglite";
import { readFileSync, readdirSync } from "node:fs";

export const actors = {
  proposer: "00000000-0000-4000-8000-000000000001",
  owner: "00000000-0000-4000-8000-000000000002",
  outsider: "00000000-0000-4000-8000-000000000003",
};
export const items = {
  offered: "00000000-0000-4000-8000-000000000011",
  target: "00000000-0000-4000-8000-000000000012",
  competing: "00000000-0000-4000-8000-000000000013",
};

// Legacy contract fixtures intentionally stop before inventory. The inventory suite
// applies the complete new migration on top, rather than mixing old triggers with new RPCs.
const migrations = readdirSync("supabase/migrations").filter(name => name.endsWith(".sql") && name < "20261019120000").sort()
  .map(name => readFileSync(`supabase/migrations/${name}`, "utf8"));

// Execute production definitions, not a second implementation of their rules.
// This is a focused fixture, not a replay of the full Supabase schema or its grants.
function latestDefinition(pattern: RegExp) {
  for (const sql of [...migrations].reverse()) {
    const matches = [...sql.matchAll(pattern)];
    if (matches.length) return matches.at(-1)![0];
  }
  throw new Error(`Missing migration definition: ${pattern}`);
}

export async function createTradeDatabase() {
  const db = new PGlite();
  await db.exec(`
    CREATE ROLE authenticated;
    CREATE SCHEMA auth;
    CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS
      $$ SELECT nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
    CREATE TYPE app_role AS ENUM ('admin', 'moderator', 'user');
    CREATE TABLE user_roles(user_id uuid, role app_role);
    CREATE TABLE user_suspensions(user_id uuid, lifted_at timestamptz);
    CREATE TABLE blocked_users(blocker_id uuid, blocked_id uuid);
    CREATE TABLE items(id uuid PRIMARY KEY, user_id uuid NOT NULL, status text NOT NULL,
      market_value integer NOT NULL, margin_down integer DEFAULT 0);
    CREATE TABLE matches(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), user_a_id uuid NOT NULL,
      user_b_id uuid NOT NULL, item_a_id uuid REFERENCES items(id), item_b_id uuid REFERENCES items(id),
      status text NOT NULL DEFAULT 'proposal', cash_amount_cents integer DEFAULT 0, cash_payer_user_id uuid,
      confirmed_by_a boolean DEFAULT false, confirmed_by_b boolean DEFAULT false,
      cancelled_at timestamptz, cancelled_by uuid, cancellation_reason text,
      created_at timestamptz DEFAULT now(), updated_at timestamptz DEFAULT now());
    CREATE TABLE match_items(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), match_id uuid REFERENCES matches(id),
      user_id uuid NOT NULL, item_id uuid REFERENCES items(id), side text CHECK(side IN ('a','b')),
      UNIQUE(match_id,item_id));
    CREATE TABLE trade_item_reservations(item_id uuid PRIMARY KEY REFERENCES items(id), match_id uuid REFERENCES matches(id) ON DELETE CASCADE);
    CREATE TABLE conversations(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), match_id uuid UNIQUE REFERENCES matches(id));
    CREATE TABLE messages(id uuid PRIMARY KEY DEFAULT gen_random_uuid(), conversation_id uuid REFERENCES conversations(id),
      sender_id uuid NOT NULL, content text NOT NULL, message_type text DEFAULT 'text', media_url text,
      read_at timestamptz, deleted_at timestamptz, deleted_by uuid, created_at timestamptz DEFAULT now());
    ALTER TABLE matches ENABLE ROW LEVEL SECURITY;
    ALTER TABLE match_items ENABLE ROW LEVEL SECURITY;
    ALTER TABLE conversations ENABLE ROW LEVEL SECURITY;
    ALTER TABLE messages ENABLE ROW LEVEL SECURITY;
    GRANT USAGE ON SCHEMA public, auth TO authenticated;
    GRANT SELECT, INSERT, UPDATE, DELETE ON matches, match_items, conversations, messages TO authenticated;
  `);
  for (const name of [
    "has_role", "is_user_suspended", "reject_suspended_user_action", "is_match_participant",
    "is_conversation_participant", "is_conversation_blocked", "create_proposal", "accept_match", "reject_match",
    "confirm_trade_delivery", "check_trade_completion", "enforce_matches_update_guard",
    "create_conversation_on_accept", "handle_trade_completion", "deactivate_items_on_trade_completion",
    "enforce_match_items_limit", "enforce_messages_insert_guard", "send_message",
  ]) {
    await db.exec(latestDefinition(new RegExp(`CREATE OR REPLACE FUNCTION public\\.${name}\\s*\\([\\s\\S]*?\\$\\$;`, "gi")));
  }
  for (const name of [
    "trg_matches_update_guard", "trg_matches_auto_complete", "trg_create_conversation_on_accept",
    "trg_handle_trade_completion", "on_trade_completed_deactivate_items", "trg_enforce_match_items_limit",
    "reject_suspended_match_write", "enforce_messages_insert_guard",
  ]) {
    await db.exec(latestDefinition(new RegExp(`CREATE TRIGGER ${name}\\s[^;]*;`, "gi")));
  }
  for (const name of [
    "Participants can view matches", "Participants can update matches",
    "Match participants can view match_items", "Match participants can view conversations",
    "Participants can view messages", "Participants can send messages",
  ]) {
    await db.exec(latestDefinition(new RegExp(`CREATE POLICY "${name}"[^;]*;`, "gi")));
  }
  await db.exec(latestDefinition(/CREATE UNIQUE INDEX IF NOT EXISTS matches_one_open_item_pair[^;]*;/gi));
  return db;
}

export async function signIn(db: PGlite, userId: string | null) {
  await db.query("SELECT set_config('request.jwt.claim.sub', $1, false)", [userId ?? ""]);
  await db.exec("RESET ROLE");
  // Mirror the Supabase read grant when the feed fixture adds swipes.
  await db.exec("DO $$ BEGIN IF to_regclass('public.swipes') IS NOT NULL THEN GRANT SELECT ON public.swipes TO authenticated; END IF; END $$");
  await db.exec("SET ROLE authenticated");
}

export async function resetTradeDatabase(db: PGlite) {
  await db.exec("RESET ROLE; TRUNCATE messages, conversations, match_items, matches, items, blocked_users, user_suspensions, user_roles CASCADE");
  for (const [id, user] of [[items.offered, actors.proposer], [items.target, actors.owner], [items.competing, actors.outsider]]) {
    await db.query("INSERT INTO items(id,user_id,status,market_value) VALUES ($1,$2,'active',10000)", [id, user]);
  }
  await signIn(db, actors.proposer);
}

// This adapter replaces only the RPC transport; services and PostgreSQL logic stay real.
export async function tradeRpc(db: PGlite, name: string, params: Record<string, unknown>) {
  const queries: Record<string, [string, unknown[]]> = {
    create_proposal_with_receipt: ["SELECT public.create_proposal_with_receipt($1::uuid,$2::uuid[],$3::uuid,$4::integer,$5::integer[]) AS value",
      [params.p_request_id, params.p_my_item_ids, params.p_their_item_id, params.p_cash_amount_cents, params.p_quantities]],
    create_proposal: ["SELECT public.create_proposal($1::uuid[],$2::uuid,$3::integer) AS value",
      [params.p_my_item_ids, params.p_their_item_id, params.p_cash_amount_cents]],
    accept_match: ["SELECT public.accept_match($1::uuid) AS value", [params.p_match_id]],
    reject_match: ["SELECT public.reject_match($1::uuid) AS value", [params.p_match_id]],
    confirm_trade_delivery: ["SELECT public.confirm_trade_delivery($1::uuid) AS value", [params.p_match_id]],
    send_message: ["SELECT to_jsonb(public.send_message($1::uuid,$2::text,$3::text,$4::text)) AS value",
      [params.p_conversation_id, params.p_content, params.p_message_type, params.p_media_url]],
  };
  if (!queries[name]) throw new Error(`Unexpected RPC: ${name}`);
  try {
    const [sql, values] = queries[name];
    const result = await db.query<{ value: unknown }>(sql, values);
    return { data: result.rows[0].value, error: null };
  } catch (error) {
    return { data: null, error };
  }
}
