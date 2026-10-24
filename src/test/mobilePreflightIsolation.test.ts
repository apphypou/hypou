import { afterEach, beforeEach, expect, it, vi } from "vitest";
const child = vi.hoisted(() => ({ spawn: vi.fn((_command: string, _args: string[], _options?: unknown) => ({ status: 0 })) }));
vi.mock("node:child_process", () => ({ spawnSync: child.spawn, default: { spawnSync: child.spawn } }));
vi.mock("../../scripts/mobile-node.mjs", () => ({ ensureMobileNode: vi.fn() }));
const argv = process.argv;
beforeEach(() => { vi.resetModules();child.spawn.mockClear(); });
afterEach(() => { process.argv = argv;vi.restoreAllMocks(); });
it("does not invoke linked database checks in explicitly local-only QA", async () => {
  process.argv = [argv[0], "mobile-preflight.mjs", "--android", "--skip-remote-db"];
  await import("../../scripts/mobile-preflight.mjs");
  expect(child.spawn.mock.calls.some(call => (call[1] as string[]).includes("db:contracts"))).toBe(false);
  expect(child.spawn.mock.calls.length).toBeGreaterThan(0);
});
it("preserves the remote database gate for the normal release preflight", async () => {
  process.argv = [argv[0], "mobile-preflight.mjs", "--android"];
  await import("../../scripts/mobile-preflight.mjs");
  expect(child.spawn.mock.calls.some(call => (call[1] as string[]).includes("db:contracts"))).toBe(true);
});
it("rejects misspelled options before running any checks", async () => {
  process.argv = [argv[0], "mobile-preflight.mjs", "--android", "--skip-remote-database"];
  vi.spyOn(process, "exit").mockImplementation(() => { throw new Error("preflight rejected unknown flag"); });
  await expect(import("../../scripts/mobile-preflight.mjs")).rejects.toThrow("preflight rejected unknown flag");
  expect(child.spawn).not.toHaveBeenCalled();
});
