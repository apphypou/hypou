import { expect, it, vi } from "vitest";
import { getRatingSummary } from "@/services/ratingSummaryService";

const { read, after } = vi.hoisted(() => ({ read: vi.fn(), after: vi.fn() }));
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: () => ({
      select: () => ({
        eq: () => ({
          order: () => ({
            limit: () => ({ gt: after, abortSignal: read }),
          }),
        }),
      }),
    }),
  },
}));

it("includes ratings after the first thousand in both the total and the average", async () => {
  const first = Array.from({ length: 1000 }, (_, id) => ({ id: String(id), score: 1 }));
  const second = Array.from({ length: 300 }, (_, id) => ({ id: String(id + 1000), score: 5 }));
  after.mockReturnValue({ abortSignal: read });
  read.mockResolvedValueOnce({ data: first, error: null }).mockResolvedValueOnce({ data: second, error: null });

  await expect(getRatingSummary("viewer", new AbortController().signal)).resolves.toEqual({ average: 1.9, count: 1300 });
  expect(after).toHaveBeenCalledExactlyOnceWith("id", "999");
  expect(read).toHaveBeenCalledTimes(2);
});
