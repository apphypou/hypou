import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { expect, it } from "vitest";

it("ships the brand font and its license without a remote CSS dependency", () => {
  const css = readFileSync(resolve("src/index.css"), "utf8");
  expect(css).not.toMatch(/@import\s+url\(['"]https:/);
  expect(css).toMatch(/font-family:\s*["']Plus Jakarta Sans["'];[\s\S]*?url\(["']?\/fonts\/plus-jakarta-sans-variable\.ttf/);
  expect(css).toMatch(/font-weight:\s*200 800/);
  const font = readFileSync(resolve("public/fonts/plus-jakarta-sans-variable.ttf"));
  expect(font.readUInt32BE(0)).toBe(0x00010000);
  expect(font.includes(Buffer.from("fvar"))).toBe(true);
  expect(readFileSync(resolve("public/fonts/OFL.txt"), "utf8")).toContain("SIL OPEN FONT LICENSE");
});
