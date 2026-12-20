import { beforeEach, expect, it, vi } from "vitest";
import { submitRating } from "@/hooks/useRatings";

const { insert, read } = vi.hoisted(() => ({ insert: vi.fn(), read: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: (table: string) => {
      const query = {
        select: () => query, eq: () => query, abortSignal: () => query,
        maybeSingle: table === "matches"
          ? async () => ({ data: { status: "completed", user_a_id: "sender", user_b_id: "receiver" }, error: null })
          : read,
        insert: () => ({ abortSignal: insert }),
      };
      return query;
    },
  },
}));

const rating = { match_id: "match", rater_id: "sender", rated_id: "receiver", score: 4 };
beforeEach(() => {
  insert.mockReset();
  read.mockReset();
});

it("confirms a committed rating whose response was lost", async () => {
  insert.mockResolvedValueOnce({ error: new Error("connection lost") });
  read.mockResolvedValueOnce({ data: { ...rating, comment: null }, error: null });
  await expect(submitRating(rating)).resolves.toBeUndefined();
  expect(insert).toHaveBeenCalledOnce();
});

it("preserves a duplicate error when the stored rating has different content", async () => {
  const duplicate = { code: "23505", message: "duplicate key" };
  insert.mockResolvedValueOnce({ error: duplicate });
  read.mockResolvedValueOnce({ data: { ...rating, score: 2, comment: null }, error: null });
  await expect(submitRating(rating)).rejects.toBe(duplicate);
  expect(insert).toHaveBeenCalledOnce();
});
