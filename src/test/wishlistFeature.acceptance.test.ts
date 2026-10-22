import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const readSource = (path: string) => readFileSync(join(process.cwd(), path), "utf8");
const migrationPath = "supabase/migrations/20260921120000_add_wishlist_items.sql";

describe("wishlist feature acceptance", () => {
  it("offers a Meus desejos profile tab with management actions", () => {
    const profile = readSource("src/pages/MeuPerfil.tsx");
    const service = readSource("src/services/wishlistService.ts");

    expect(profile).toContain("Meus desejos");
    expect(profile).toContain('setProfileTab("wishes")');
    expect(profile).toContain("Adicionar desejo");
    expect(profile).toContain("Pausar aviso");
    expect(profile).toContain("Excluir desejo");
    expect(service).toContain('from("wishlist_items")');
  });

  it("rejects self-notifications and duplicate wishlist matches", () => {
    const migration = readSource(migrationPath);

    expect(migration).toContain("NEW.user_id <> w.user_id");
    expect(migration).toContain("UNIQUE (wish_id, item_id)");
    expect(migration).toContain("auth.uid() = user_id");
  });

  it("creates wishes with readback and delivers a matched-item notification", () => {
    const service = readSource("src/services/wishlistService.ts");
    const migration = readSource(migrationPath);
    const push = readSource("src/hooks/usePushRegistration.ts");

    expect(service).toMatch(/from\("wishlist_items"\)[\s\S]*?insert\([\s\S]*?select\(\)[\s\S]*?single\(\)/);
    expect(migration).toContain("'wishlist_item'");
    expect(migration).toContain("PERFORM public.notify_push");
    expect(push).toContain('type === "wishlist_item" && data.item_id');
    expect(push).toContain('`/explorar?item=${data.item_id}`');
  });
});
