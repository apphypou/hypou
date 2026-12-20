import { supabase } from "@/integrations/supabase/client";
import { createTraceId, logError, logInfo } from "@/lib/observability";

export type CallKind = "video" | "audio";

export interface CallTokenResponse {
  token: string;
  url: string;
  room_name: string;
  call_session_id: string;
  kind: CallKind;
  caller_id: string;
  callee_id: string;
  conversation_id: string;
}

export async function startCall(conversationId: string, kind: CallKind): Promise<CallTokenResponse> {
  return invokeCallToken({ action: "start", conversation_id: conversationId, kind }, "call_start");
}

export async function joinCall(callSessionId: string): Promise<CallTokenResponse> {
  return invokeCallToken({ action: "join", call_session_id: callSessionId }, "call_join");
}

async function invokeCallToken(body: Record<string, string>, action: "call_start" | "call_join"): Promise<CallTokenResponse> {
  const traceId = createTraceId("call");
  const startedAt = performance.now();
  logInfo("call.token_started", action, traceId);
  try {
    const { data, error } = await supabase.functions.invoke("livekit-token", {
      body,
      headers: { "x-hypou-trace-id": traceId },
    });
    if (error) throw error;
    if ((data as any)?.error) throw new Error((data as any).error);
    logInfo("call.token_completed", action, traceId, { durationMs: Math.round(performance.now() - startedAt) });
    return data as CallTokenResponse;
  } catch (error) {
    logError("call.token_failed", action, traceId, error, { durationMs: Math.round(performance.now() - startedAt) });
    throw error;
  }
}

export async function acceptCall(callSessionId: string) {
  const { error } = await supabase
    .from("call_sessions")
    .update({ status: "accepted" })
    .eq("id", callSessionId);
  if (error) throw error;
}

export async function declineCall(callSessionId: string) {
  const { error } = await supabase
    .from("call_sessions")
    .update({ status: "declined" })
    .eq("id", callSessionId);
  if (error) throw error;
}

const pendingCallEndKey = (userId: string) => `hypou:pending-call-ends:${userId}`;
const callEndsInFlight = new Map<string, Promise<void>>();

function readPendingCallEnds(userId: string): string[] {
  try {
    const ids: unknown = JSON.parse(localStorage.getItem(pendingCallEndKey(userId)) ?? "[]");
    return Array.isArray(ids) ? ids.filter((id): id is string => typeof id === "string") : [];
  } catch {
    return [];
  }
}

function writePendingCallEnds(userId: string, ids: string[]) {
  try {
    const key = pendingCallEndKey(userId);
    if (ids.length) localStorage.setItem(key, JSON.stringify(ids));
    else localStorage.removeItem(key);
  } catch {
    // Attempt the live request even if device storage is unavailable.
  }
}

function sendCallEnd(userId: string, callSessionId: string): Promise<void> {
  const key = `${userId}:${callSessionId}`;
  const inFlight = callEndsInFlight.get(key);
  if (inFlight) return inFlight;

  const request = (async () => {
    const { data: { session } } = await supabase.auth.getSession();
    if (session?.user.id !== userId) return;

    const { error } = await supabase
      .from("call_sessions")
      .update({ status: "ended" })
      .eq("id", callSessionId)
      .in("status", ["ringing", "accepted"])
      .setHeader("Authorization", `Bearer ${session.access_token}`)
      .abortSignal(AbortSignal.timeout(8000));
    if (error) throw error;
    writePendingCallEnds(userId, readPendingCallEnds(userId).filter((id) => id !== callSessionId));
  })().finally(() => callEndsInFlight.delete(key));
  callEndsInFlight.set(key, request);
  return request;
}

export async function endCall(callSessionId: string, userId: string) {
  const pending = readPendingCallEnds(userId);
  if (!pending.includes(callSessionId)) writePendingCallEnds(userId, [...pending, callSessionId]);
  await sendCallEnd(userId, callSessionId);
}

export function reconcilePendingCallEnds(userId: string) {
  return Promise.allSettled(readPendingCallEnds(userId).map((id) => sendCallEnd(userId, id)));
}

export async function markMissed(callSessionId: string) {
  const { error } = await supabase
    .from("call_sessions")
    .update({ status: "missed" })
    .eq("id", callSessionId);
  if (error) throw error;
}
