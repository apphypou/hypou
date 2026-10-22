import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

describe("Explore swipe action icon weight", () => {
  it("renders filled hearts and bold X icons", () => {
    const source = readFileSync(
      join(process.cwd(), "src/components/SwipeCard/SwipeActionButtons.tsx"),
      "utf8",
    );

    expect(source.match(/<Heart[\s\S]*?fill="currentColor"/g)).toHaveLength(2);
    expect(source.match(/<X[\s\S]*?strokeWidth=\{3\.2\}/g)).toHaveLength(2);
  });
});
