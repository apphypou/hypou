import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

describe("Explore swipe action icons", () => {
  it("uses X and heart while preserving the existing action colors", () => {
    const source = readFileSync(
      join(process.cwd(), "src/components/SwipeCard/SwipeActionButtons.tsx"),
      "utf8",
    );

    expect(source).toContain('import { Heart, X } from "lucide-react"');
    expect(source).toContain("<X className=\"h-6 w-6\"");
    expect(source).toContain("<Heart className=\"h-6 w-6\"");
    expect(source).not.toContain("ThumbsDown");
    expect(source).not.toContain("ThumbsUp");
    expect(source).toContain('color: "hsl(var(--flop))"');
    expect(source).toContain("bg-flop text-flop-foreground");
    expect(source).toContain('color: "hsl(var(--hype))"');
    expect(source).toContain("bg-hype text-white");
  });
});
