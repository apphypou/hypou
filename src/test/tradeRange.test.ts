import { expect, it } from "vitest";
import { getTradeRange } from "@/lib/tradeRange";
it.each([
  [3333, 10, 15, { min: 2999, max: 3832 }],
  [10000, 10, 15, { min: 9000, max: 11500 }],
  [1, 50, 50, { min: 0, max: 1 }],
  [2147483647, 50, 50, { min: 1073741823, max: 3221225470 }],
] as const)("matches integer database boundaries for %i cents", (value, down, up, expected) => {
  expect(getTradeRange(value, down, up)).toEqual(expected);
});
