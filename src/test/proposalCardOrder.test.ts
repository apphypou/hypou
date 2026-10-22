import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const source = readFileSync(join(process.cwd(), "src/pages/Matches.tsx"), "utf8");
const card = source.slice(
  source.indexOf("aria-label={`Abrir proposta:"),
  source.indexOf("{/* ===== FULLSCREEN ITEM DETAIL POPUP ===== */}"),
);

describe("proposal card reading order", () => {
  it("shows the person, negotiation status and chat before the product", () => {
    const product = card.indexOf("alt={match.item_b.name}");
    expect(product).toBeGreaterThan(0);
    expect(card.indexOf("match.other_user.avatar_url")).toBeLessThan(product);
    expect(card.indexOf("{badge &&")).toBeLessThan(product);
    expect(card.indexOf("handleOpenChat(match.id)")).toBeLessThan(product);
  });

  it("separates the proposal details from the person header", () => {
    expect(card).toContain("border-t border-foreground/10");
    expect(card.indexOf("border-t border-foreground/10")).toBeLessThan(card.indexOf("alt={match.item_b.name}"));
  });
});
