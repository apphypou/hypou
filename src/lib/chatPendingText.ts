import { Capacitor } from "@capacitor/core";
import { readDurableWriteCheckpoint, updateDurableWriteCheckpoint } from "@/lib/writeAttempt";

const prefix = "hypou:pending-chat:";
const recoveryKey = "hypou:chat-send-recovery";

export type TextAttempt = { draft: string; requestId: string };
type PendingText = { draft: string; attempts?: TextAttempt[] };
type Recovery = Record<string, PendingText>;

export const usesDurablePendingChat = () => Capacitor.isNativePlatform() && Capacitor.getPlatform() === "android";

export const pendingTextKey = (userId: string, conversationId: string) =>
  prefix + userId + ":" + conversationId;

function parsePendingText(saved: string | null): PendingText | undefined {
  try {
    const value = JSON.parse(saved ?? "null");
    if (typeof value?.draft !== "string") return;
    const attempts = Array.isArray(value.attempts)
      ? value.attempts.filter((attempt: TextAttempt | null) =>
        typeof attempt?.draft === "string" && typeof attempt.requestId === "string")
      : typeof value.requestId === "string"
        ? [{ draft: typeof value.attemptedText === "string" ? value.attemptedText : value.draft.trim(), requestId: value.requestId }]
        : [];
    return attempts.length ? { draft: value.draft, attempts } : { draft: value.draft };
  } catch {
    // Ignore invalid saved drafts.
  }
}

export function readPendingText(key: string): PendingText | undefined {
  try {
    const saved = sessionStorage.getItem(key)
      ?? (Capacitor.isNativePlatform() && !usesDurablePendingChat() ? localStorage.getItem(key) : null);
    return parsePendingText(saved);
  } catch {
    // The composer can still type when session storage is unavailable.
  }
}

function readLegacyRecovery(): Recovery {
  const recovery: Recovery = {};
  try {
    for (let index = 0; index < localStorage.length; index++) {
      const key = localStorage.key(index);
      if (!key?.startsWith(prefix)) continue;
      const pending = parsePendingText(localStorage.getItem(key));
      if (pending?.attempts?.length) recovery[key] = pending;
    }
  } catch { /* Legacy storage can be unavailable. */ }
  return recovery;
}

export async function loadDurablePendingText(key: string): Promise<PendingText | undefined> {
  const session = readPendingText(key);
  if (session) return session;
  const existing = await readDurableWriteCheckpoint(recoveryKey);
  const saved = existing ?? await updateDurableWriteCheckpoint(recoveryKey, current => current ?? JSON.stringify(readLegacyRecovery()));
  return (JSON.parse(saved ?? "{}") as Recovery)[key];
}

export async function persistPendingText(key: string, pending: PendingText): Promise<void> {
  if (!usesDurablePendingChat()) return;
  await updateDurableWriteCheckpoint(recoveryKey, saved => {
    const recovery = saved === undefined ? readLegacyRecovery() : JSON.parse(saved) as Recovery;
    if (pending.attempts?.length) {
      const attemptedDraft = pending.attempts.some((attempt) => attempt.draft === pending.draft.trim());
      recovery[key] = { ...pending, draft: attemptedDraft ? pending.draft : "" };
    } else {
      delete recovery[key];
    }
    return JSON.stringify(recovery);
  });
}

export function writePendingText(key: string, pending: PendingText) {
  try {
    if (pending.attempts?.length) sessionStorage.setItem(key, JSON.stringify(pending));
    else if (pending.draft.trim()) sessionStorage.setItem(key, JSON.stringify({ draft: pending.draft }));
    else sessionStorage.removeItem(key);
  } catch {
    // The current composer still keeps its attempt in memory.
  }

  if (!Capacitor.isNativePlatform() || usesDurablePendingChat()) return;
  try {
    if (pending.attempts?.length) {
      // Only attempted sends survive a process restart. Keep newer typing in the session.
      const attemptedDraft = pending.attempts.some((attempt) => attempt.draft === pending.draft.trim());
      localStorage.setItem(key, JSON.stringify({ ...pending, draft: attemptedDraft ? pending.draft : "" }));
    } else {
      localStorage.removeItem(key);
    }
  } catch {
    // Native recovery is best-effort when persistent storage is unavailable.
  }
}

export function clearPendingText(key: string, requestId: string) {
  try {
    const pending = readPendingText(key);
    const attempt = pending?.attempts?.find((entry) => entry.requestId === requestId);
    if (!pending || !attempt) return;
    const remaining = {
      draft: pending.draft.trim() === attempt.draft ? "" : pending.draft,
      attempts: pending.attempts?.filter((entry) => entry.requestId !== requestId),
    };
    writePendingText(key, remaining);
    void persistPendingText(key, remaining).catch(() => {});
  } catch {
    // Storage can be unavailable in restricted browser contexts.
  }
}

function clearPendingChatStorage(storage: Storage) {
  for (let i = storage.length - 1; i >= 0; i--) {
    const key = storage.key(i);
    if (key?.startsWith(prefix)) storage.removeItem(key);
  }
}

export async function clearPendingChats() {
  try {
    clearPendingChatStorage(sessionStorage);
  } catch {
    // Session storage can be unavailable in restricted browser contexts.
  }
  if (Capacitor.isNativePlatform()) {
    try {
      clearPendingChatStorage(localStorage);
    } catch {
      // Persistent storage can be unavailable in restricted browser contexts.
    }
  }
  // Keep the migration marker so a legacy draft cannot reappear after sign-out.
  if (usesDurablePendingChat()) {
    await updateDurableWriteCheckpoint(recoveryKey, () => "{}").catch(() => {});
  }
}
