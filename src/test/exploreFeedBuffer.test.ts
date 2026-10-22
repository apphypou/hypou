import { describe, expect, it } from "vitest";
import { cycleExploreItems } from "@/lib/exploreFeed";

const mergeUniqueItems = <T extends { id: string }>(primary: T[], fallback: T[]) => {
  const seen = new Set(primary.map((item) => item.id));
  return [...primary, ...fallback.filter((item) => !seen.has(item.id))];
};

describe("explore feed buffer", () => {
  it("fills a tiny recommended feed with fallback items without duplicates", () => {
    const result = mergeUniqueItems([{ id: "a" }], [{ id: "a" }, { id: "b" }, { id: "c" }]);
    expect(result.map((item) => item.id)).toEqual(["a", "b", "c"]);
  });

  it("keeps unseen items first during the current cycle", () => {
    const items = [{ id: "a" }, { id: "b" }, { id: "c" }];

    expect(cycleExploreItems(items, new Set(["a"]))).toEqual([{ id: "b" }, { id: "c" }]);
  });

  it("restarts from the first item as soon as the current cycle ends", () => {
    const items = [{ id: "a" }, { id: "b" }];

    expect(cycleExploreItems(items, new Set(["a", "b"]))).toEqual(items);
  });

  it("keeps a genuinely empty catalog empty", () => {
    expect(cycleExploreItems([], new Set())).toEqual([]);
  });
});
