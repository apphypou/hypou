import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const source = readFileSync(join(process.cwd(), "src/pages/Matches.tsx"), "utf8");

describe("proposal card hierarchy", () => {
  it("shows the listed product and distinguishes item and cash offers", () => {
    expect(source).toContain("Você recebe");
    expect(source).toContain("match.item_b.name");
    expect(source).toContain("Oferta em dinheiro:");
    expect(source).toContain("tradeItemLabel(offeredItems[0])");
  });

  it("gives the person a visible avatar and keeps status secondary", () => {
    expect(source).toContain("h-9 w-9 shrink-0 rounded-full");
    expect(source).toContain("h-1.5 w-1.5 rounded-full bg-current");
    expect(source).not.toContain("inline-block max-w-full truncate rounded-full border px-2 py-0.5");
  });

  it("signals that the proposal filters continue horizontally", () => {
    expect(source).toContain("maskImage: \"linear-gradient(to right,");
    expect(source).toContain("overflow-x-auto");
  });
});
