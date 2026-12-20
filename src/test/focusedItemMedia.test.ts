import { beforeEach, describe, expect, it, vi } from "vitest";

const state = vi.hoisted(() => ({
  focused: {
    id: "item-1",
    user_id: "seller-1",
    status: "active",
    item_images: [],
    item_videos: { id: "video-1", video_url: "video.mp4", thumbnail_url: null },
  },
  profile: { user_id: "seller-1", display_name: "Ana", avatar_url: null, location: "São Paulo", created_at: "2026-01-01" },
  rows: [] as any[],
  profiles: [] as any[],
}));

const { itemsQuery, profilesQuery } = vi.hoisted(() => {
  let items: any;
  let profiles: any;
  items = {
    select: vi.fn(() => items),
    eq: vi.fn(() => items),
    gt: vi.fn(() => items),
    gte: vi.fn(() => items),
    lte: vi.fn(() => items),
    order: vi.fn(() => items),
    single: vi.fn(async () => ({ data: state.focused, error: null })),
    maybeSingle: vi.fn(async () => ({ data: state.focused, error: null })),
    abortSignal: vi.fn(() => items),
    range: vi.fn(async () => ({ data: state.rows, error: null })),
  };
  profiles = {
    select: vi.fn(() => profiles),
    eq: vi.fn(() => profiles),
    maybeSingle: vi.fn(async () => ({ data: state.profile, error: null })),
    abortSignal: vi.fn(() => profiles),
    in: vi.fn(async () => ({ data: state.profiles, error: null })),
  };
  return { itemsQuery: items, profilesQuery: profiles };
});

vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: vi.fn((table: string) => table === "items" ? itemsQuery : profilesQuery),
  },
}));

import { getItemById, getPublicExploreItems } from "@/services/itemService";

describe("item media hydration", () => {
  beforeEach(() => {
    state.focused = {
      id: "item-1",
      user_id: "seller-1",
      status: "active",
      item_images: [],
      item_videos: { id: "video-1", video_url: "video.mp4", thumbnail_url: null },
    };
    state.profile = { user_id: "seller-1", display_name: "Ana", avatar_url: null, location: "São Paulo", created_at: "2026-01-01" };
    state.rows = [];
    state.profiles = [];
  });

  it("keeps seller details and the one-to-one video when opening a focused item", async () => {
    const item = await getItemById("item-1", true);

    expect(item).toMatchObject({
      profiles: { user_id: "seller-1", display_name: "Ana" },
      item_videos: [{ id: "video-1", video_url: "video.mp4", thumbnail_url: null }],
    });
  });

  it("normalizes the public feed's one-to-one video relation to the card's array shape", async () => {
    state.rows = [{
      id: "item-1",
      user_id: "seller-1",
      item_images: [{ id: "image-1", image_url: "image.jpg", position: 0 }],
      item_videos: { id: "video-1", video_url: "video.mp4", thumbnail_url: null },
    }];
    state.profiles = [state.profile];

    const page = await getPublicExploreItems(0, 50, { categories: [], valueRange: [0, null] });

    expect(page[0].item_videos).toEqual([{ id: "video-1", video_url: "video.mp4", thumbnail_url: null }]);
  });
});
