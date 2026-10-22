export const moderationReasonCodes = [
  "legitimate",
  "sexual_content",
  "prohibited_item",
] as const;

export type ModerationDecision = {
  decision: "approved" | "rejected";
  reason_code: (typeof moderationReasonCodes)[number];
  reason: string;
};

export const parseModerationDecision = (raw: unknown): ModerationDecision | null => {
  if (typeof raw !== "string") return null;

  let value: unknown;
  try {
    value = JSON.parse(raw.trim());
  } catch {
    const start = raw.indexOf("{");
    const end = raw.lastIndexOf("}");
    if (start < 0 || end <= start) return null;
    try {
      value = JSON.parse(raw.slice(start, end + 1));
    } catch {
      return null;
    }
  }

  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  const candidate = value as Record<string, unknown>;
  if (
    (candidate.decision !== "approved" && candidate.decision !== "rejected") ||
    !moderationReasonCodes.includes(candidate.reason_code as ModerationDecision["reason_code"]) ||
    (candidate.decision === "approved") !== (candidate.reason_code === "legitimate") ||
    typeof candidate.reason !== "string" ||
    candidate.reason.trim().length === 0
  ) return null;

  return {
    decision: candidate.decision,
    reason_code: candidate.reason_code as ModerationDecision["reason_code"],
    reason: candidate.reason.trim().slice(0, 500),
  };
};
