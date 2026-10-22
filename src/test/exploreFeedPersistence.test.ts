import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

describe("Explore feed persistence", () => {
  it("keeps the loaded buffer while a signed-in swipe is persisted", () => {
    const source = readFileSync(resolve(process.cwd(), "src/pages/Explorar.tsx"), "utf8");
    const persistence = source.slice(
      source.indexOf("const recordSwipeInBackground"),
      source.indexOf("const handleSwipeComplete"),
    );

    expect(persistence).not.toContain("setQueryData");
  });
});
