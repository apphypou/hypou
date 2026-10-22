import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

describe("OTP input contrast", () => {
  it("uses a thicker white border around every code slot", () => {
    const source = readFileSync(join(process.cwd(), "src/components/ui/input-otp.tsx"), "utf8");

    expect(source).toContain("border-y-2 border-r-2 border-white/60");
    expect(source).toContain("first:border-l-2");
  });
});
