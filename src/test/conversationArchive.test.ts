import { describe, expect, it, vi } from "vitest";
import { shouldShowInMainConversationList } from "@/lib/conversationArchive";

describe("shouldShowInMainConversationList", () => {
  it("hides archived conversations from the main list", () => {
    expect(
      shouldShowInMainConversationList(
        { id: "c1", unread_count: 0, last_message: { sender_id: "me" } as any },
        new Set(["c1"]),
        "me",
      ),
    ).toBe(false);
  });

  it("returns archived conversations to the main list when a new incoming message is unread", () => {
    expect(
      shouldShowInMainConversationList(
        { id: "c1", unread_count: 2, last_message: { sender_id: "them" } as any },
        new Set(["c1"]),
        "me",
      ),
    ).toBe(true);
  });
});


vi.mock("@/integrations/supabase/client", async () => ({
  supabase: (await import("./helpers/mockSupabase")).mockSupabaseClient,
}));

it("confirms all archived conversations after losing the write response", async () => {
  const { archiveConversations } = await import("@/services/messageService");
  const { makeQueryBuilder, mockSupabaseClient } = await import("./helpers/mockSupabase");
  const write = makeQueryBuilder(null, { message: "Timeout" });
  write.then = (resolve: (result: unknown) => void) => Promise.resolve({ error: { message: "Timeout" }, status: 0 }).then(resolve);
  const read = makeQueryBuilder([{ conversation_id: "a" }, { conversation_id: "b" }]);
  read.in = vi.fn(() => read);
  mockSupabaseClient.from.mockReturnValueOnce(write).mockReturnValueOnce(read);

  await expect(archiveConversations(["a", "b"], "viewer")).resolves.toBeUndefined();
  expect(write.abortSignal).toHaveBeenCalledWith(expect.any(AbortSignal));
  expect(read.eq).toHaveBeenCalledWith("user_id", "viewer");
  expect(read.in).toHaveBeenCalledWith("conversation_id", ["a", "b"]);
});
