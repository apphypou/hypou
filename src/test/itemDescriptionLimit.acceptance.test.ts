import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

describe("limite da descrição do anúncio", () => {
  it.each(["NovoItem", "EditarItem"])("permite 5000 caracteres em %s sem truncar ao salvar", (page) => {
    const source = readFileSync(join(process.cwd(), "src/pages", `${page}.tsx`), "utf8");
    expect(source).toContain("maxLength={5000}");
    expect(source).toContain("{itemDesc.length}/5000");
    expect(source).toContain("itemDesc.trim().slice(0, 5000)");
  });
});
