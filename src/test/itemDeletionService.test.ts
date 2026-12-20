import { beforeEach, describe, expect, it, vi } from "vitest";

const query = vi.hoisted(() => {
  const builder: any = {
    select: vi.fn(),
    eq: vi.fn(),
    gt: vi.fn(),
    is: vi.fn(),
    neq: vi.fn(),
    abortSignal: vi.fn(),
    rpc: vi.fn(),
    single: vi.fn(),
    maybeSingle: vi.fn(),
  };
  builder.select.mockReturnValue(builder);
  builder.eq.mockReturnValue(builder);
  builder.gt.mockReturnValue(builder);
  builder.is.mockReturnValue(builder);
  builder.neq.mockReturnValue(builder);
  builder.abortSignal.mockReturnValue(builder);
  return builder;
});

vi.mock("@/integrations/supabase/client", () => ({
  supabase: { from: vi.fn(() => query), rpc: query.rpc },
}));

import { getEditableItemById, getItemById, softDeleteItem } from "@/services/itemService";

describe("focused item lookup after deletion", () => {
  beforeEach(() => {
    query.eq.mockClear();
    query.single.mockReset();
    query.maybeSingle.mockReset().mockResolvedValue({ data: null, error: null });
  });

  it("requires an active item for Explorar and treats a removed item as absent", async () => {
    query.maybeSingle.mockResolvedValue({ data: null, error: null });

    await expect(getItemById("deleted-item", true)).resolves.toBeNull();
    expect(query.eq).toHaveBeenCalledWith("status", "active");
    expect(query.maybeSingle).toHaveBeenCalledOnce();
  });

  it("still loads removed items for historical or owner views", async () => {
    query.single.mockResolvedValue({ data: { id: "deleted-item", status: "deleted", item_images: [] }, error: null });

    await expect(getItemById("deleted-item")).resolves.toMatchObject({ status: "deleted", item_images: [] });
    expect(query.eq).not.toHaveBeenCalledWith("status", "active");
  });

  it("limits editing to the owner's current listings", async () => {
    await expect(getEditableItemById("foreign-item", "viewer", new AbortController().signal)).resolves.toBeNull();
    expect(query.eq.mock.calls).toEqual([["id", "foreign-item"], ["user_id", "viewer"]]);
    expect(query.is).toHaveBeenCalledWith("deleted_at", null);
    expect(query.neq).toHaveBeenCalledWith("status", "deleted");
    expect(query.maybeSingle).toHaveBeenCalledOnce();
  });
});

describe("item deletion with a missing receipt", () => {
  const error = { message: "Connection interrupted" };

  beforeEach(() => {
    query.eq.mockClear();
    query.maybeSingle.mockReset();
  });

  it("recovers only after verifying the owner's exact item is deleted", async () => {
    query.rpc.mockReturnValueOnce({
      error,
      abortSignal: async () => ({ error, status: 0 }),
    });
    query.maybeSingle.mockResolvedValueOnce({ data: { id: "item" }, error: null });

    await expect(softDeleteItem("item", "owner")).resolves.toBeUndefined();
    expect(query.eq.mock.calls).toEqual([["id", "item"], ["user_id", "owner"], ["status", "deleted"]]);
  });

  it.each([0, 403])("keeps the failure when deletion cannot be verified (%s)", async (status) => {
    query.rpc.mockReturnValueOnce({ error, abortSignal: async () => ({ error, status }) });
    query.maybeSingle.mockResolvedValueOnce({ data: null, error: null });

    await expect(softDeleteItem("item", "owner")).rejects.toBe(error);
    expect(query.maybeSingle).toHaveBeenCalledTimes(status === 0 ? 1 : 0);
  });
});
