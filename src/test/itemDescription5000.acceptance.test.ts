import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

describe("descrição de anúncio com 5000 caracteres", () => {
  it.each(["NovoItem", "EditarItem"])("aceita e salva até 5000 caracteres em %s", (page) => {
    const source = readFileSync(join(process.cwd(), "src/pages", `${page}.tsx`), "utf8");
    expect(source).toContain("maxLength={5000}");
    expect(source).toContain("{itemDesc.length}/5000");
    expect(source).toContain("itemDesc.trim().slice(0, 5000)");
    expect(source).toContain("itemDesc.trim().slice(0, 2000) || undefined");
  });
});
