// @vitest-environment node
import { createServer } from "node:http";
import { spawn } from "node:child_process";
import { expect, it } from "vitest";

it("rejects failed or invalid database responses without logging bodies or credentials", async () => {
  let status = 200;
  let body = "[]";
  const server = createServer((request, response) => {
    const site = request.url === "/";
    response.writeHead(site ? 200 : status, { "Content-Type": site ? "text/html" : "application/json" });
    response.end(site ? "site" : body);
  });
  await new Promise<void>(resolve => server.listen(0, "127.0.0.1", resolve));
  const address = server.address();
  if (!address || typeof address === "string") throw new Error("Expected a local TCP listener");
  const url = `http://127.0.0.1:${address.port}`;
  try {
    for (const [nextStatus, nextBody, expected] of [
      [200, "[]", 0], [503, "private-error-body", 1],
      [200, "private-error-body", 1], [200, '{"error":"private-error-body"}', 1],
    ] as const) {
      status = nextStatus;
      body = nextBody;
      const result = await new Promise<{ code: number | null; output: string }>((resolve, reject) => {
        const child = spawn(process.execPath, ["scripts/health-check.mjs"], {
          env: { ...process.env, HYPOU_SITE_URL: url, VITE_SUPABASE_URL: url, VITE_SUPABASE_PUBLISHABLE_KEY: "test-public-key" },
        });
        let output = "";
        child.stdout.on("data", chunk => { output += chunk; });
        child.stderr.on("data", chunk => { output += chunk; });
        child.on("error", reject);
        child.on("close", code => resolve({ code, output }));
      });
      expect(result.code, result.output).toBe(expected);
      expect(result.output).not.toContain("private-error-body");
      expect(result.output).not.toContain("test-public-key");
    }
  } finally {
    await new Promise<void>((resolve, reject) => server.close(error => error ? reject(error) : resolve()));
  }
}, 30_000);
