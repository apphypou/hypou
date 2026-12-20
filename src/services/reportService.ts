import { supabase } from "@/integrations/supabase/client";

export const createReport = async (reporterId: string, reportedUserId: string, reason: string, description?: string) => {
  const { error } = await supabase
    .from("reports")
    .insert({ reporter_id: reporterId, reported_user_id: reportedUserId, reason, description })
    .abortSignal(AbortSignal.timeout(8000));
  if (!error) return;
  let pending: { reason: string; description: string | null } | null = null;
  try {
    const result = await supabase.from("reports").select("reason, description")
      .eq("reporter_id", reporterId).eq("reported_user_id", reportedUserId)
      .eq("status", "pending").abortSignal(AbortSignal.timeout(4000)).maybeSingle();
    if (!result.error) pending = result.data;
  } catch {
    // Preserve the original write failure when its outcome cannot be checked.
  }
  if (!pending) throw error;
  if (pending.reason === reason && (pending.description ?? "") === (description ?? "")) return;
  throw new Error("Já existe uma denúncia em análise para este usuário. Os novos detalhes não foram enviados.");
};

const readBlock = (blockerId: string, blockedId: string) =>
  supabase.from("blocked_users").select("blocked_id")
    .eq("blocker_id", blockerId).eq("blocked_id", blockedId)
    .abortSignal(AbortSignal.timeout(4000)).maybeSingle();

export const blockUser = async (blockerId: string, blockedId: string) => {
  const { error, status } = await supabase
    .from("blocked_users")
    .upsert(
      { blocker_id: blockerId, blocked_id: blockedId },
      { onConflict: "blocker_id,blocked_id", ignoreDuplicates: true },
    )
    .abortSignal(AbortSignal.timeout(8000));
  if (!error) return;

  if (status === 0 || status >= 500) {
    const receipt = await readBlock(blockerId, blockedId);
    if (!receipt.error && receipt.data?.blocked_id === blockedId) return;
  }
  throw error;
};

export const unblockUser = async (blockerId: string, blockedId: string) => {
  const { error, status } = await supabase
    .from("blocked_users")
    .delete()
    .eq("blocker_id", blockerId)
    .eq("blocked_id", blockedId)
    .abortSignal(AbortSignal.timeout(8000));
  if (!error) return;

  if (status === 0 || status >= 500) {
    const receipt = await readBlock(blockerId, blockedId);
    if (!receipt.error && receipt.data === null) return;
  }
  throw error;
};

export const getBlockedUserIds = async (blockerId: string) => {
  const { data, error } = await supabase
    .from("blocked_users")
    .select("blocked_id")
    .eq("blocker_id", blockerId);

  if (error) throw error;

  return (data || []).map((row) => row.blocked_id);
};

export const getBlockedUsers = async () => {
  const { data, error } = await supabase.rpc("get_my_blocked_users")
    .abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
  return data || [];
};

export const isConversationBlocked = async (conversationId: string) => {
  const { data, error } = await supabase.rpc("is_conversation_blocked" as never, {
    p_conversation_id: conversationId,
  } as never).abortSignal(AbortSignal.timeout(8000));

  if (error) throw error;
  return Boolean(data);
};
