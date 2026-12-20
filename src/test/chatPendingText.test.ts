import { Capacitor } from "@capacitor/core";
import { afterEach, expect, it, vi } from "vitest";
import { clearPendingChats, clearPendingText, pendingTextKey, readPendingText, writePendingText } from "@/lib/chatPendingText";

afterEach(() => {
  sessionStorage.clear();
  localStorage.clear();
  vi.restoreAllMocks();
});

it("restores an unacknowledged send only in its account and conversation", () => {
  const key = pendingTextKey("ana", "first");
  const pending = { draft: "Mensagem", attempts: [{ draft: "Mensagem", requestId: "first-attempt" }] };
  writePendingText(key, pending);
  expect(readPendingText(key)).toEqual(pending);
  expect(readPendingText(pendingTextKey("bruno", "first"))).toBeUndefined();
  expect(readPendingText(pendingTextKey("ana", "second"))).toBeUndefined();
  clearPendingChats();
  expect(readPendingText(key)).toBeUndefined();
});

it("keeps the newer pending send when an older acknowledgement arrives", () => {
  const key = pendingTextKey("ana", "first");
  const newer = { draft: "Segundo envio", attempts: [{ draft: "Segundo envio", requestId: "new-attempt" }] };
  writePendingText(key, newer);
  clearPendingText(key, "old-attempt");
  expect(readPendingText(key)).toEqual(newer);
  clearPendingText(key, newer.attempts[0].requestId);
  expect(readPendingText(key)).toBeUndefined();
});

it("restores the legacy pending format and preserves a different draft after acknowledgement", () => {
  const key = pendingTextKey("ana", "first");
  sessionStorage.setItem(key, JSON.stringify({ draft: "Texto novo", attemptedText: "Texto enviado", requestId: "legacy" }));
  expect(readPendingText(key)).toEqual({
    draft: "Texto novo", attempts: [{ draft: "Texto enviado", requestId: "legacy" }],
  });
  clearPendingText(key, "legacy");
  expect(readPendingText(key)).toEqual({ draft: "Texto novo" });
});

it("restores a native pending send after WebView recreation, but never restores it to a different account", () => {
  vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(true);
  const key = pendingTextKey("ana", "first");
  const pending = { draft: "Mensagem", attempts: [{ draft: "Mensagem", requestId: "first-attempt" }] };
  writePendingText(key, pending);
  sessionStorage.clear();
  expect(readPendingText(key)).toEqual(pending);
  expect(readPendingText(pendingTextKey("bruno", "first"))).toBeUndefined();

  clearPendingText(key, "first-attempt");
  expect(localStorage.getItem(key)).toBeNull();
  expect(readPendingText(key)).toBeUndefined();

  writePendingText(key, pending);
  clearPendingChats();
  expect(localStorage.getItem(key)).toBeNull();
  expect(readPendingText(key)).toBeUndefined();
});

it("keeps typing without a native send in session storage and respects an erased input", () => {
  vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(true);
  const key = pendingTextKey("ana", "first");
  writePendingText(key, { draft: "Nunca enviado" });
  expect(localStorage.getItem(key)).toBeNull();

  const attempts = [{ draft: "Texto tentado", requestId: "unconfirmed" }];
  writePendingText(key, { draft: "Ainda digitando", attempts });
  expect(readPendingText(key)).toEqual({ draft: "Ainda digitando", attempts });
  sessionStorage.clear();
  expect(readPendingText(key)).toEqual({ draft: "", attempts });
});
