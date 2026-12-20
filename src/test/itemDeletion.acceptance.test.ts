import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";

const migration = readFileSync("supabase/migrations/20260925120000_keep_deleted_items_deleted.sql", "utf8");
const profile = readFileSync("src/pages/MeuPerfil.tsx", "utf8");
const explore = readFileSync("src/pages/Explorar.tsx", "utf8");

describe("item deletion contract", () => {
  it("closes every open proposal involving a removed item and informs the other participant", () => {
    expect(migration).toMatch(/match_items mi[\s\S]*mi\.item_id = new\.id/i);
    expect(migration).toMatch(/status in \('proposal', 'accepted'\)/i);
    expect(migration).toMatch(/insert into public\.notifications/i);
  });

  it("never changes a deleted item back to inactive when a trade completes", () => {
    expect(migration).toMatch(/status = 'inactive'[\s\S]*status <> 'deleted'/i);
  });

  it("does not tell the owner that retained photos were erased", () => {
    expect(profile).not.toContain("todas as fotos serão apagadas");
  });

  it("checks a focused explore item against its current active state", () => {
    expect(explore).toContain("getItemById(focusedItemId!, true,");
    for (const event of ["UPDATE", "DELETE"]) {
      const subscription = explore.split("\n").find(line => line.includes(`table: "items", event: "${event}"`));
      for (const key of ["explore-items", "recommended-items", "explore-focused-item", "wish-matches"]) {
        expect(subscription).toContain(`["${key}"`);
      }
    }
  });
});
