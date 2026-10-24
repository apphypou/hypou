// @vitest-environment node
import { readFileSync } from "node:fs";
import { runInNewContext } from "node:vm";
import { describe, expect, it } from "vitest";
import { z } from "zod";

const userId = "d5c032ea-f5d9-4a1b-998e-7e362931c95c";
const cases = [
  ["admin-members", "requestSchema", { action: "list" }, {}],
  ["admin-members", "requestSchema", { action: "invite", email: "qa@example.invalid", role: "moderator" }, { action: "invite", email: "bad", role: "owner" }],
  ["admin-members", "requestSchema", { action: "set_role", userId, role: "user" }, { action: "set_role", userId: "invalid", role: "user" }],
  ["admin-waitlist", "requestSchema", { action: "list", page: 1, pageSize: 100 }, { action: "list", pageSize: 101 }],
  ["admin-waitlist", "requestSchema", { action: "export", query: "q".repeat(120) }, { action: "export", query: "q".repeat(121) }],
  ["validate-item-price", "BodySchema", { name: "Câmera", category: "Eletrônicos", value_cents: 100 }, { name: "Câmera", category: "Eletrônicos", value_cents: 0.5 }],
  ["validate-item-price", "BodySchema", { name: "n".repeat(255), category: "Eletrônicos", value_cents: 0 }, { name: "n".repeat(256), category: "Eletrônicos", value_cents: 0 }],
  ["livekit-token", "BodySchema", { action: "start", conversation_id: userId, kind: "audio" }, { action: "start", conversation_id: "invalid", kind: "audio" }],
  ["livekit-token", "BodySchema", { action: "join", call_session_id: userId }, { action: "other", call_session_id: userId }],
  ["delete-account", "uuidSchema", userId, "invalid"],
] as const;

function schemaFor(endpoint: string, name: string): z.ZodType {
  const source = readFileSync(`supabase/functions/${endpoint}/index.ts`, "utf8");
  const expression = source.match(new RegExp(`const ${name} = ([\\s\\S]*?);`))?.[1];
  if (!expression) throw new Error(`Missing actual request schema: ${endpoint}`);
  return runInNewContext(`(${expression})`, { z });
}

describe("Edge request contracts with patched Zod", () => {
  it.each(cases)("%s / %s preserves accepted and rejected inputs", (endpoint, name, valid, invalid) => {
    const schema = schemaFor(endpoint, name);
    expect(schema.safeParse(valid).success).toBe(true);
    const result = schema.safeParse(invalid);
    expect(result.success).toBe(false);
    if (!result.success) {
      expect(result.error).toBeInstanceOf(z.ZodError);
      expect(result.error.flatten()).toHaveProperty("fieldErrors");
    }
  });

  it.each(["admin-members", "admin-waitlist", "validate-item-price", "livekit-token", "delete-account"])("%s pins the patched Deno dependency", (endpoint) => {
    expect(readFileSync(`supabase/functions/${endpoint}/index.ts`, "utf8")).toContain('from "npm:zod@4.6.7"');
  });
});
