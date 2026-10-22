/** The caller supplies an identity already verified by Auth, never a body user_id. */
export async function requestAccountDeletion(
  identity: { id: string; appleSubject?: string },
  code: unknown,
  operations: { revoke: (code: string, subject: string) => Promise<void>; enqueue: (id: string) => Promise<void> },
) {
  if (!identity.id) throw new Error("Unauthorized");
  let appleRevocation: "not_applicable" | "revoked" | "manual_required" = "not_applicable";
  if (identity.appleSubject) {
    if (typeof code === "string" && code.trim()) {
      // A supplied code must belong to this account. Never swallow a mismatch.
      await operations.revoke(code, identity.appleSubject);
      appleRevocation = "revoked";
    } else {
      // Apple TN3194: fulfill data deletion even when a revocable token is unavailable.
      appleRevocation = "manual_required";
    }
  }
  await operations.enqueue(identity.id);
  return { success: true, scheduled: true, apple_revocation: appleRevocation };
}
