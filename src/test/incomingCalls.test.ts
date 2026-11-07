import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { notificationPath } from "@/lib/notificationPath";

const readSource = (path: string) => readFileSync(join(process.cwd(), path), "utf8");

describe("incoming calls", () => {
  it("keeps a bounded fallback only while realtime is degraded", () => {
    const source = readSource("src/hooks/useIncomingCalls.ts");

    expect(source).toContain('table: "call_sessions"');
    expect(source).not.toContain("window.setInterval(loadLatestRinging, 3000)");
    expect(source).toContain("cancelled || healthy || document.visibilityState");
    expect(source).toContain("window.clearTimeout(retryTimer)");
    expect(source).toContain('.eq("status", "ringing")');
    expect(source).toContain('window.addEventListener("hypou:incoming-call-push", onIncomingCallPush)');
    expect(source).toContain('window.removeEventListener("hypou:incoming-call-push", onIncomingCallPush)');
  });

  it("uses a foreground call push to trigger the immediate server refresh", () => {
    const source = readSource("src/hooks/usePushRegistration.ts");

    expect(source).toContain('data.type === "call" && data.call_session_id');
    expect(source).toContain('new CustomEvent("hypou:incoming-call-push")');
  });

  it("opens the associated conversation for a missed-call notification", () => {
    expect(notificationPath({ type: "missed_call", data: { conversation_id: "conversation" } })).toBe("/chat/conversation");
  });
});
