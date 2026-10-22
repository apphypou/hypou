import { beforeEach, describe, expect, it, vi } from "vitest";

const query = vi.hoisted(() => {
  const builder: any = {
    select: vi.fn(),
    eq: vi.fn(),
    gt: vi.fn(),
    single: vi.fn(),
    maybeSingle: vi.fn(),
  };
  builder.select.mockReturnValue(builder);
  builder.eq.mockReturnValue(builder);
  builder.gt.mockReturnValue(builder);
  return builder;
});

vi.mock("@/integrations/supabase/client", () => ({
  supabase: { from: vi.fn(() => query) },
}));

import { getItemById } from "@/services/itemService";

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
});
